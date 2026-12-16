package a2.model

// ai-assisted: #20 (B)
/** Typed cell value returned by analyses so all text and number formatting stays in `a2.report`. */
enum ReportCell:
  /** Plain text value (e.g. entity name, cuisine key, or label). */
  case Text(value: String)

  /** Integer count or rank value (e.g. Q1 rank `1` to `4`). */
  case Count(value: Int)

  // ai-assisted: #14 (R)
  /** Numeric metric formatted to 2 decimal places by `a2.report` via `Rounding.round2dp`.
    *
    * Uses `BigDecimal` for exact sums (Q1 totals, so ties do not depend on row order)
    * and `Double` for means and rates.
    */
  case Decimal(value: Double | BigDecimal)

/** Structured output of a single analysis, ready for generic rendering by `a2.report`.
  *
  * @param id   section identifier (strictly `"Q1"`, `"Q2"`, `"Q3"`, or `"Q4"` for required outputs,
  *             used by `a2.report` to emit `== <id> ==` headers)
  * @param rows ordered table rows, each represented as a sequence of typed `ReportCell` values
  */
final case class ReportSection(
  id: String,
  rows: Vector[Vector[ReportCell]]
)