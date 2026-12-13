package a2.io

import a2.model.{DataQualitySummary, Order, ParseError, ParseErrorKind}
import scala.collection.BufferedIterator
import scala.io.Source
import scala.util.Using

/** Loads the columns used by the restaurant analyses and counts rejected CSV records. */
object CsvLoader:
  private val required = Vector(
    "customer_id", "restaurant_name", "cuisine_type", "day_of_the_week", "cost_of_the_order", "delivery_time"
  )

  private case class Record(raw: String, fields: Vector[String])

  /** Reads a UTF-8 CSV file, returning either a file/header error or the accepted orders and quality counts. */
  def load(path: String): Either[String, (Vector[Order], DataQualitySummary)] =
    Using(Source.fromFile(path, "UTF-8")) { source =>
      val chars = source.buffered
      val records = Iterator.continually(()).takeWhile(_ => chars.hasNext)
        .map(_ => readRecord(chars)).filter(_.raw.trim.nonEmpty)
      records.nextOption().toRight("CSV header is missing").flatMap { header =>
        val names = header.fields.map(_.stripPrefix("\uFEFF").trim)
        val columns = names.zipWithIndex.toMap
        val missing = required.filterNot(columns.contains)
        if missing.nonEmpty then Left(s"CSV header is missing: ${missing.mkString(", ")}")
        else Right(loadRecords(records, columns, names.size))
      }
    }.toEither.left.map(_.getMessage).flatten

  // Keep the original text for duplicate checks while decoding quoted field values.
  private def readRecord(chars: BufferedIterator[Char]): Record =
    val raw = new StringBuilder
    val field = new StringBuilder
    val fields = Vector.newBuilder[String]
    var quoted = false
    var finished = false
    while chars.hasNext && !finished do
      val ch = chars.next()
      if !quoted && (ch == '\n' || ch == '\r') then
        if ch == '\r' && chars.headOption.contains('\n') then chars.next()
        finished = true
      else
        raw += ch
        ch match
          case '"' if quoted && chars.headOption.contains('"') =>
            raw += chars.next()
            field += '"'
          case '"' if quoted || field.isEmpty => quoted = !quoted
          case ',' if !quoted =>
            fields += field.result()
            field.clear()
          case other => field += other
    fields += field.result()
    Record(raw.result(), fields.result())

  private def loadRecords(
      records: Iterator[Record], columns: Map[String, Int], width: Int
  ): (Vector[Order], DataQualitySummary) =
    val orders = Vector.newBuilder[Order]
    var seen = Set.empty[String]
    var errors = Map.empty[ParseErrorKind, Int]
    for (record, index) <- records.zipWithIndex do
      val number = index + 1
      val parsed =
        if seen.contains(record.raw) then Left(ParseError.DuplicateRecord(number))
        else parse(record.fields, columns, width, number)
      parsed match
        case Right(order) =>
          orders += order
          seen += record.raw
        case Left(error) =>
          errors = errors.updated(error.kind, errors.getOrElse(error.kind, 0) + 1)
    val accepted = orders.result()
    (accepted, DataQualitySummary(accepted.size, errors))

  private def parse(
      fields: Vector[String], columns: Map[String, Int], width: Int, number: Int
  ): Either[ParseError, Order] =
    def value(name: String): String = fields(columns(name)).trim
    def numeric(name: String): Either[ParseError, Double] =
      value(name).toDoubleOption.filter(_.isFinite).toRight(ParseError.BadNumber(number, name, fields(columns(name))))

    if fields.size != width then Left(ParseError.WrongColumnCount(number, width, fields.size))
    else required.find(name => value(name).isEmpty) match
      case Some(name) => Left(ParseError.MissingField(number, name))
      case None =>
        for
          cost <- numeric("cost_of_the_order")
          delivery <- numeric("delivery_time")
        yield Order(value("customer_id"), value("restaurant_name"), value("cuisine_type"), value("day_of_the_week"), cost, delivery)
