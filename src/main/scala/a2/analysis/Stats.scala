package a2.analysis

import java.math.{BigDecimal as JBigDecimal, MathContext, RoundingMode}

/** Generic grouping, aggregation, and ranking operations for immutable sequences. */
object Stats:
  // ai-assisted: #2 (E)
  /** Returns up to `n` items in ascending sort-key order. */
  def topN[A, K: Ordering](items: Seq[A], n: Int)(sortKey: A => K): Vector[A] =
    // 1. Return an empty vector immediately if zero or fewer items were requested.
    // 2. Otherwise, sort by the key for each item, take up to n items, and collect them in a vector.
    if n <= 0 then Vector.empty
    else items.sortBy(sortKey).iterator.take(n).toVector

  /** Takes a percentage of the sorted items, rounding the number to keep up. */
  def topPercent[A, K: Ordering](items: Seq[A], percent: Double)(sortKey: A => K): Vector[A] =
    // 1. Divide the percentage by 100 and multiply by the number of items.
    // 2. Round up to a whole item. For example, 30% of 7 gives 2.1, so keep 3.
    val count = math.ceil(percent / 100.0 * items.size).toInt
    // 3. Pass that count and the same sort key to topN to select the items.
    topN(items, count)(sortKey)

  /** Sums the extracted values, returning the numeric type's zero for an empty input. */
  def sumBy[A, N: Numeric](items: Seq[A])(extract: A => N): N =
    // 1. Visit each item and use extract to read its numeric value, such as an order cost.
    // 2. Add those values together using the Numeric instance for N.
    items.iterator.map(extract).sum

  /** Sums finite decimal values without rounding intermediate totals. */
  private[analysis] def decimalSumBy[A](items: Seq[A])(extract: A => Double): BigDecimal =
    val total = items.foldLeft(JBigDecimal.ZERO) { (sum, item) =>
      sum.add(JBigDecimal.valueOf(extract(item)))
    }
    BigDecimal(total)

  // ai-assisted: #3 (E)
  /** Averages the extracted values as a `Double`, returning `0.0` for an empty input. */
  def meanBy[A, N: Numeric](items: Seq[A])(extract: A => N): Double =
    val numeric = summon[Numeric[N]]
    // 1. Let the decimal helper sum finite values before dividing by the count.
    //    The sum may exceed the Double range even when its mean fits.
    var nonFiniteSum = 0.0
    val mean = decimalMeanBy(items) { item =>
      val value = numeric.toDouble(extract(item))
      if value.isFinite then value
      else
        // 2. Preserve the usual Double result for callers supplying infinity or NaN.
        nonFiniteSum += value
        0.0
    }
    if nonFiniteSum == 0.0 then mean.value else nonFiniteSum

  /** An exact quotient of a decimal total and a positive divisor. */
  private[analysis] final case class DecimalMean(total: JBigDecimal, divisor: BigInt):
    private val decimalDivisor = new JBigDecimal(divisor.bigInteger)

    /** The cost ranking key, rounded directly to cents. */
    lazy val rounded: BigDecimal = BigDecimal(total.divide(decimalDivisor, 2, RoundingMode.HALF_UP))

    /** Converts the mean to the numeric type used by the analysis result. */
    def value: Double = total.divide(decimalDivisor, MathContext.DECIMAL128).doubleValue()

    /** Compares the fractions by cross multiplication so equality is preserved. */
    def <(other: DecimalMean): Boolean =
      total.multiply(other.decimalDivisor).compareTo(other.total.multiply(decimalDivisor)) < 0

  private val zeroMean = DecimalMean(JBigDecimal.ZERO, BigInt(1))

  /** Averages finite decimal values, keeping the total and count until division is needed. */
  private[analysis] def decimalMeanBy[A](items: Seq[A])(extract: A => Double): DecimalMean =
    // 1. Convert each accepted value to decimal before adding it to the exact total.
    val (total, count) = items.foldLeft((JBigDecimal.ZERO, 0)) { case ((sum, n), item) =>
      (sum.add(JBigDecimal.valueOf(extract(item))), n + 1)
    }
    if count == 0 then zeroMean else DecimalMean(total, BigInt(count))

  /** Averages the supplied means with equal weight, returning zero for an empty input. */
  private[analysis] def meanOfMeans(means: Seq[DecimalMean]): DecimalMean =
    if means.isEmpty then zeroMean
    else
      // 1. Find the least common multiple of the divisors so all fractions use the same units.
      val common = means.foldLeft(BigInt(1)) { (multiple, mean) =>
        multiple / multiple.gcd(mean.divisor) * mean.divisor
      }
      // 2. Scale each numerator to that denominator and add each restaurant's mean once.
      val sum = means.foldLeft(JBigDecimal.ZERO) { (total, mean) =>
        val factor = new JBigDecimal((common / mean.divisor).bigInteger)
        total.add(mean.total.multiply(factor))
      }
      // 3. Divide the sum of the fractions by the number of restaurants.
      DecimalMean(sum, common * means.size)
      
  // ai-assisted: #4 (E)
  /** Groups items by key and computes one aggregate for each group. */
  def groupAggregate[A, K, V](items: Seq[A])(key: A => K)(agg: Seq[A] => V): Map[K, V] =
    // 1. Use key to group items with the same key value.
    // 2. For each (groupKey, group), apply agg to the whole group to produce one result.
    // 3. The arrow pairs the original key with that result. toMap collects the pairs for lookup by key.
    items.groupBy(key).iterator.map { case (groupKey, group) =>
      groupKey -> agg(group)
    }.toMap
