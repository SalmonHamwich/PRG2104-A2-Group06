package a2.model

// ai-assisted: #20 (B)
/** Shared 2-decimal rounding utility used across `a2.analysis` and `a2.report`. */
object Rounding:

  // ai-assisted: #14 (R)
  /** Rounds a `Double` or `BigDecimal` to 2 decimal places using Scala `BigDecimal.apply` and `HALF_UP`.
    *
    * Non-finite `Double` values (`NaN`, `Infinity`) return `0.00` instead of throwing.
    * Shared by `a2.analysis` (for Q1/Q3 tie-break keys) and `a2.report` (for printing
    * `ReportCell.Decimal` values) so tie comparisons and printed outputs always agree.
    *
    * @param value numeric value to round (`BigDecimal` for exact sums, `Double` for means and rates)
    * @return scale-2 `BigDecimal` rounded half-up, or `0.00` for non-finite `Double` inputs
    */
  def round2dp(value: Double | BigDecimal): BigDecimal = value match
    case decimal: BigDecimal => decimal.setScale(2, BigDecimal.RoundingMode.HALF_UP)
    case number: Double if number.isFinite =>
      BigDecimal(number).setScale(2, BigDecimal.RoundingMode.HALF_UP)
    case _ => BigDecimal("0.00")