package a2.model

/** Shared 2-decimal rounding utility used across `a2.analysis` and `a2.report`. */
object Rounding:

  /** Rounds `value` to 2 decimal places using Scala `BigDecimal.apply` and `HALF_UP`.
    *
    * Uses `BigDecimal(value)` (matching `"%.2f"` decimal rounding, e.g. `1.005` -> `1.01`)
    * rather than Java's `new java.math.BigDecimal(value)`. Shared by `a2.analysis`
    * (for Q1/Q3 tie-break keys) and `a2.report` (for printing `ReportCell.Decimal` values)
    * so tie comparisons and printed outputs always agree.
    *
    * Non-finite inputs (`NaN` or `Infinity`, e.g. from empty-dataset division) safely fall back
    * to `0.00` instead of throwing an exception; analyses should still avoid producing non-finite
    * results (e.g. returning `0.0` for empty inputs).
    *
    * @param value numeric value to round
    * @return scale-2 `BigDecimal` rounded half-up, or `0.00` if `value` is not finite
    */
  def round2dp(value: Double): BigDecimal =
    if !value.isFinite then BigDecimal("0.00")
    else BigDecimal(value).setScale(2, BigDecimal.RoundingMode.HALF_UP)
