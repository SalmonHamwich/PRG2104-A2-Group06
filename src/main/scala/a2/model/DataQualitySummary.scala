package a2.model

// ai-assisted: #20 (B)
/** Summary of CSV ingestion and validation outcomes.
  *
  * Only `accepted` and `errorsByKind` are stored so the invariants
  * `rejected == errorsByKind.values.sum` and `read == accepted + rejected`
  * hold by construction and can never contradict each other.
  *
  * @param accepted     number of records accepted as valid `Order` instances
  * @param errorsByKind rejection counts keyed by `ParseErrorKind`
  */
final case class DataQualitySummary(
  accepted: Int,
  errorsByKind: Map[ParseErrorKind, Int]
):
  /** Total number of rejected records, derived from `errorsByKind`. */
  def rejected: Int = errorsByKind.values.sum

  /** Total number of non-blank data records read after the header (`accepted + rejected`). */
  def read: Int = accepted + rejected

  /** Returns the rejection count for `kind`, or `0` if none occurred. */
  def countOf(kind: ParseErrorKind): Int =
    errorsByKind.getOrElse(kind, 0)
