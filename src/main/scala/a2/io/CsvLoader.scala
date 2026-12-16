package a2.io

import a2.model.{DataQualitySummary, Order, ParseError, ParseErrorKind}
import scala.io.Source
import scala.util.Using

/** Loads the columns used by the restaurant analyses and counts rejected CSV records. */
object CsvLoader:
  private val required = Vector(
    "customer_id",
    "restaurant_name",
    "cuisine_type",
    "day_of_the_week",
    "cost_of_the_order",
    "delivery_time"
  )

  private final case class Record(raw: String, fields: Vector[String])

  // ai-assisted: #26 (B)
  private enum QuoteState:
    case Unquoted, InQuotes, QuoteInQuotes

  // Immutable character-scanner state for RFC 4180 CSV parsing via foldLeft.
  private final case class ParseState(
    records: Vector[Record] = Vector.empty,
    fields: Vector[String] = Vector.empty,
    fieldChars: List[Char] = Nil,
    rawChars: List[Char] = Nil,
    quoteState: QuoteState = QuoteState.Unquoted,
    skipNextLf: Boolean = false
  ):
    /** Advances the CSV scanner state by one character. */
    def step(ch: Char): ParseState =
      if skipNextLf && ch == '\n' then copy(skipNextLf = false)
      else
        val current = if skipNextLf then copy(skipNextLf = false) else this
        (current.quoteState, ch) match
          case (QuoteState.Unquoted, '\r') =>
            current.flushRecord(nextSkipLf = true)
          case (QuoteState.Unquoted, '\n') =>
            current.flushRecord(nextSkipLf = false)
          case (QuoteState.Unquoted, ',') =>
            current.flushField
          case (QuoteState.Unquoted, '"') if current.fieldChars.isEmpty =>
            current.copy(rawChars = ch :: current.rawChars, quoteState = QuoteState.InQuotes)
          case (QuoteState.Unquoted, other) =>
            current.appendChar(other)
          case (QuoteState.InQuotes, '"') =>
            current.copy(rawChars = ch :: current.rawChars, quoteState = QuoteState.QuoteInQuotes)
          // ai-assisted: #28 (D)
          // Store a line break inside quotes as "\n" even when the file uses "\r\n" (Windows), so values don't depend on line endings.
          case (QuoteState.InQuotes, '\n') =>
            current.fieldChars match
              case '\r' :: rest =>
                current.copy(fieldChars = '\n' :: rest, rawChars = '\n' :: current.rawChars)
              case _ =>
                current.appendChar('\n')
          case (QuoteState.InQuotes, other) =>
            current.appendChar(other)
          case (QuoteState.QuoteInQuotes, '"') =>
            current.copy(
              fieldChars = '"' :: current.fieldChars,
              rawChars = '"' :: current.rawChars,
              quoteState = QuoteState.InQuotes
            )
          case (QuoteState.QuoteInQuotes, ',') =>
            current.flushField.copy(quoteState = QuoteState.Unquoted)
          case (QuoteState.QuoteInQuotes, '\r') =>
            current.flushRecord(nextSkipLf = true)
          case (QuoteState.QuoteInQuotes, '\n') =>
            current.flushRecord(nextSkipLf = false)
          case (QuoteState.QuoteInQuotes, other) =>
            current.appendChar(other).copy(quoteState = QuoteState.Unquoted)

    /** Flushes any trailing buffered record at EOF and returns all non-blank records. */
    def finish: Vector[Record] =
      if rawChars.isEmpty && fields.isEmpty && fieldChars.isEmpty then records
      else flushRecord(nextSkipLf = false).records

    private def appendChar(ch: Char): ParseState =
      copy(fieldChars = ch :: fieldChars, rawChars = ch :: rawChars)

    private def flushField: ParseState =
      copy(
        fields = fields :+ fieldChars.reverse.mkString,
        fieldChars = Nil,
        rawChars = ',' :: rawChars
      )

    private def flushRecord(nextSkipLf: Boolean): ParseState =
      val raw = rawChars.reverse.mkString
      val nextRecords =
        if raw.trim.isEmpty then records
        else records :+ Record(raw, fields :+ fieldChars.reverse.mkString)
      ParseState(records = nextRecords, skipNextLf = nextSkipLf)

  // Immutable accumulator for accepted orders, seen raw records, and per-kind rejection counts.
  private final case class LoadState(
    orders: Vector[Order] = Vector.empty,
    seen: Set[String] = Set.empty,
    errors: Map[ParseErrorKind, Int] = Map.empty
  ):
    /** Records an accepted order and adds its raw record text to the seen set. */
    def accept(order: Order, raw: String): LoadState =
      copy(orders = orders :+ order, seen = seen + raw)

    /** Increments the rejection count for the given error's kind. */
    def reject(error: ParseError): LoadState =
      copy(errors = errors.updated(error.kind, errors.getOrElse(error.kind, 0) + 1))

  /** Reads a UTF-8 CSV file, returning either a file/header error or the accepted orders and quality counts. */
  def load(path: String): Either[String, (Vector[Order], DataQualitySummary)] =
    Using(Source.fromFile(path, "UTF-8")) { source =>
      val records = parseRecords(source)
      records.headOption.toRight("CSV header is missing").flatMap { header =>
        val names = header.fields.map(_.stripPrefix("\uFEFF").trim)
        val columns = names.zipWithIndex.toMap
        val missing = required.filterNot(columns.contains)
        if missing.nonEmpty then Left(s"CSV header is missing: ${missing.mkString(", ")}")
        else Right(loadRecords(records.tail, columns, names.size))
      }
    }.toEither.left
      .map(e => Option(e.getMessage).filter(_.nonEmpty).getOrElse(e.getClass.getSimpleName))
      .flatten

  // Parse all non-blank RFC 4180 CSV records in one immutable foldLeft over characters.
  private def parseRecords(chars: Iterator[Char]): Vector[Record] =
    chars.foldLeft(ParseState())((state, ch) => state.step(ch)).finish

  private def loadRecords(
    records: Vector[Record],
    columns: Map[String, Int],
    width: Int
  ): (Vector[Order], DataQualitySummary) =
    val finalState = records.zipWithIndex.foldLeft(LoadState()) { case (state, (record, index)) =>
      val number = index + 1
      val parsed =
        if state.seen.contains(record.raw) then Left(ParseError.DuplicateRecord(number))
        else parse(record.fields, columns, width, number)
      parsed match
        case Right(order) => state.accept(order, record.raw)
        case Left(error)  => state.reject(error)
    }
    (finalState.orders, DataQualitySummary(finalState.orders.size, finalState.errors))

  private def parse(
    fields: Vector[String],
    columns: Map[String, Int],
    width: Int,
    number: Int
  ): Either[ParseError, Order] =
    def value(name: String): String = fields(columns(name)).trim
    def numeric(name: String): Either[ParseError, Double] =
      value(name).toDoubleOption
        .filter(_.isFinite)
        .toRight(ParseError.BadNumber(number, name, fields(columns(name))))

    if fields.size != width then Left(ParseError.WrongColumnCount(number, width, fields.size))
    else
      required.find(name => value(name).isEmpty) match
        case Some(name) => Left(ParseError.MissingField(number, name))
        case None =>
          for
            cost <- numeric("cost_of_the_order")
            delivery <- numeric("delivery_time")
          yield Order(
            value("customer_id"),
            value("restaurant_name"),
            value("cuisine_type"),
            value("day_of_the_week"),
            cost,
            delivery
          )