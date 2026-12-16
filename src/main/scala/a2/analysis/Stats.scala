package a2.analysis

/** Generic grouping, aggregation, and ranking operations for immutable sequences. */
object Stats:
  // ai-assisted: #2 (E)
  /** Returns up to n items in ascending sort-key order. */
  def topN[A, K: Ordering](items: Seq[A], n: Int)(sortKey: A => K): Vector[A] =
    // 1. Return an empty vector immediately if zero or fewer items were requested.
    // 2. Otherwise, sort by the key for each item, take up to n items, and collect them in a vector.
    if n <= 0 then Vector.empty
    else items.sortBy(sortKey).iterator.take(n).toVector

  /** Takes a percentage of the sorted items, rounding the count up. */
  def topPercent[A, K: Ordering](items: Seq[A], percent: Double)(sortKey: A => K): Vector[A] =
    // 1. Divide the percentage by 100 and multiply by the number of items.
    // 2. Round up to a whole item. For example, 30% of 7 gives 2.1, so keep 3.
    val count = math.ceil(percent / 100.0 * items.size).toInt
    // 3. Pass that count and the same sort key to topN to select the items.
    topN(items, count)(sortKey)

  // ai-assisted: #23 (R)
  /** Sums the extracted values with an immutable fold, returning the numeric type's zero for an empty input. */
  def sumBy[A, N: Numeric](items: Seq[A])(extract: A => N): N =
    val numeric = summon[Numeric[N]]
    // 1. Start from the numeric type's zero value (e.g. 0.0 for Double, 0 for Int).
    // 2. Fold left over items, adding each extracted value without mutating state.
    items.foldLeft(numeric.zero)((acc, item) => numeric.plus(acc, extract(item)))

  // ai-assisted: #3 (E)
  // ai-assisted: #23 (R)
  /** Averages the extracted values as a Double, returning 0.0 for an empty input. */
  def meanBy[A, N: Numeric](items: Seq[A])(extract: A => N): Double =
    val numeric = summon[Numeric[N]]
    // 1. Guard empty inputs so we never divide 0.0 by 0 and produce NaN.
    // 2. Convert each extracted value to Double once so Int totals cannot overflow.
    // 3. For finite values, sum in BigDecimal via sumBy and divide in decimal precision (Decimal128)
    // so row order and binary float drift cannot skew 2-dp ties or equal-threshold comparisons.
    // 4. For non-finite inputs (NaN/Infinity), fall back to Double using sumBy so standard Double semantics hold.
    if items.isEmpty then 0.0
    else
      val doubles = items.map(item => numeric.toDouble(extract(item)))
      // ai-assisted: #30 (D)
      if doubles.forall(_.isFinite) then
        (sumBy(doubles)(BigDecimal(_)) / BigDecimal(doubles.size)).toDouble
      else
        sumBy(doubles)(identity) / doubles.size

  // ai-assisted: #4 (E)
  /** Groups items by key and computes one aggregate for each group. */
  def groupAggregate[A, K, V](items: Seq[A])(key: A => K)(agg: Seq[A] => V): Map[K, V] =
    // 1. Use key to group items with the same key value.
    // 2. For each (groupKey, group), apply agg to the whole group to produce one result.
    // 3. The arrow pairs the original key with that result. toMap collects the pairs for lookup by key.
    items.groupBy(key).iterator.map { case (groupKey, group) =>
      groupKey -> agg(group)
    }.toMap