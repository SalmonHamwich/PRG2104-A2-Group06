package a2.model

/** Shared 2-decimal rounding utility used across `a2.analysis` and `a2.report`. */
object Rounding:

  // ai-assisted: #14 (R)
  /** Rounds an exact decimal or a floating-point metric to cents using HALF_UP.
    * Non-finite floating-point metrics retain the report fallback of 0.00.
    */
  def round2dp(value: Double | BigDecimal): BigDecimal = value match
    case decimal: BigDecimal => decimal.setScale(2, BigDecimal.RoundingMode.HALF_UP)
    case number: Double if number.isFinite =>
      BigDecimal(number).setScale(2, BigDecimal.RoundingMode.HALF_UP)
    case _ => BigDecimal("0.00")
