package a2.model

// ai-assisted: #20 (B)
/** Categories of record-level parsing and validation errors.
  *
  * Declaration order defines the fixed, deterministic order used by `a2.report`
  * when printing per-error counts via `ParseErrorKind.values`.
  */
enum ParseErrorKind:
  /** Record's parsed column count does not match the CSV header's column count. */
  case WrongColumnCount

  /** A column named in `submission.json` is empty after trimming whitespace. */
  case MissingField

  /** A column listed in `numericColumns` fails finite `Double` parsing. */
  case BadNumber

  /** Record's full raw text matches an earlier accepted record. */
  case DuplicateRecord

/** Algebraic data type representing why a non-blank CSV data record was rejected. */
sealed trait ParseError:
  /** 1-based index of the non-blank data record after the CSV header. */
  def recordNumber: Int

  /** Error category used to aggregate and report rejection counts. */
  def kind: ParseErrorKind

/** Concrete `ParseError` variants scoped under `ParseError` to avoid colliding with `ParseErrorKind`. */
object ParseError:

  /** Error indicating that a record's field count differs from the header's column count.
    *
    * @param recordNumber 1-based non-blank data record index after the header
    * @param expected     number of columns declared in the CSV header
    * @param actual       number of columns parsed in this record
    */
  final case class WrongColumnCount(
    recordNumber: Int,
    expected: Int,
    actual: Int
  ) extends ParseError:
    override def kind: ParseErrorKind = ParseErrorKind.WrongColumnCount

  /** Error indicating that a column named in `submission.json` is empty after trimming whitespace.
    *
    * Checked before numeric parsing so empty numeric cells report `MissingField`
    * rather than `BadNumber`.
    *
    * @param recordNumber 1-based non-blank data record index after the header
    * @param fieldName    CSV header name of the missing column
    */
  final case class MissingField(
    recordNumber: Int,
    fieldName: String
  ) extends ParseError:
    override def kind: ParseErrorKind = ParseErrorKind.MissingField

  /** Error indicating that a column listed in `numericColumns` could not be parsed as a finite `Double`.
    *
    * @param recordNumber 1-based non-blank data record index after the header
    * @param fieldName    CSV header name of the invalid numeric column
    * @param rawValue     original cell text that failed numeric parsing
    */
  final case class BadNumber(
    recordNumber: Int,
    fieldName: String,
    rawValue: String
  ) extends ParseError:
    override def kind: ParseErrorKind = ParseErrorKind.BadNumber

  /** Error indicating that a record's complete raw text is identical to an earlier accepted record.
    *
    * @param recordNumber 1-based non-blank data record index after the header
    */
  final case class DuplicateRecord(
    recordNumber: Int
  ) extends ParseError:
    override def kind: ParseErrorKind = ParseErrorKind.DuplicateRecord
