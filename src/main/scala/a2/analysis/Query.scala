package a2.analysis
/** Composed queries for Distinct Challenges (connects Q1-Q3) */

/** A composable transformation from a sequence of `A` values to a sequence of `B` values. */
// ai-assisted: #8 (E)
trait Query[-A, +B]:
  // Calling run supplies the input sequence. Each concrete query defines how to produce its output.
  /** Applies the query to the given input. */
  def run(input: Seq[A]): Seq[B]

  // ai-assisted: #5 (E)
  /** Transforms each output value in order. */
  def map[C](f: B => C): Query[A, C] =
    // 1. input => builds a new query. Its body runs when that query receives input.
    // 2. Run the current query first, then apply f to each output value.
    input => run(input).map(f)

  // ai-assisted: #5 (E)
  /** Keeps the output values that satisfy the predicate, preserving their order. */
  def filter(p: B => Boolean): Query[A, B] =
    // 1. Run the current query to obtain its output values.
    // 2. Test each value with p and keep the ones that return true, in their original order.
    input => run(input).filter(p)

  // ai-assisted: #5 (E)
  /** Passes the output of this query to the next query as its input. */
  def andThen[C](next: Query[B, C]): Query[A, C] =
    // 1. Evaluate the inner run(input) to get the current query’s entire result sequence.
    // 2. Give that sequence to next.run and return the next query’s result.
    input => next.run(run(input))

/** Factories for query stages that can be composed with other queries. */
object Query:
  /** Returns one key and aggregate pair per group, in unspecified order. */
  def groupAggregate[A, K, V](key: A => K)(agg: Seq[A] => V): Query[A, (K, V)] =
    // 1. When this query runs, Stats uses key to form the groups and agg to summarize each one.
    // 2. Iterate over the resulting map to collect its (key, result) pairs in a vector.
    input => Stats.groupAggregate(input)(key)(agg).iterator.toVector

  /** Sorts the input in ascending sort-key order using the supplied sorting key. */
  def sortBy[A, K: Ordering](sortKey: A => K): Query[A, A] =
    // 1. When this query runs, sortKey tells sortBy which value to compare for each item.
    // 2. Return the input items ordered by those values. For Q2, the key is the cuisine name.
    input => input.sortBy(sortKey)

  /** Keeps up to `n` items in ascending sort-key order. */
  def topN[A, K: Ordering](n: Int)(sortKey: A => K): Query[A, A] =
    // 1. Build a query that remembers n and the sort key.
    // 2. When input arrives, Stats.topN sorts it and returns up to n items.
    input => Stats.topN(input, n)(sortKey)

  /** Keeps a percentage of the sorted items, rounding the number to keep up. */
  def topPercent[A, K: Ordering](percent: Double)(sortKey: A => K): Query[A, A] =
    // 1. Build a query that remembers the percentage and the sort key.
    // 2. When input arrives, Stats.topPercent uses its size to calculate how many sorted items to keep.
    input => Stats.topPercent(input, percent)(sortKey)

  /** Computes one context value from the full input and pairs it with each item in order. */
  def attachContext[A, C](compute: Seq[A] => C): Query[A, (A, C)] =
    input =>
      // 1. Call compute once on the entire input. In Q3 this gives the mean of all restaurant delivery averages.
      val context = compute(input)
      // 2. Pair each item with that same value so later stages can use it even after the list is shortened.
      input.map(item => (item, context))
