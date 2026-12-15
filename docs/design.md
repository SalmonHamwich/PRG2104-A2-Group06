# Design

Date: 14/12/2026

## 1. Group Setup

- Group Number: 6
- Dataset: #4 - NYC Restaurants - Food Ordering & Delivery
- Group Parameters: N = 4, AGG = mean, P = 30%, Q4 twist = repeat
- Distinction Challenge: D1 - Composable query API

## 2. Q1-Q4 Column Choices

- Q1 (Top 4): `entity = restaurant_name`, `metric = cost_of_the_order`, `agg = sum`
  - Groups accepted rows by `restaurant_name`, sums `cost_of_the_order`, sorts by value descending (ties equal at 2 decimal places ordered by name ascending), and outputs the first 4 as `rank|name|value`. Ranks are 1-based positions (1 to 4) in the sorted list, so tied values receive consecutive ranks.
- Q2 (Mean per group): `group = cuisine_type`, `value = cost_of_the_order`
  - Groups accepted rows by `cuisine_type`, computes the mean of `cost_of_the_order`, and sorts by key ascending (`key|value`).
- Q3 (Top 30% + condition): `entity = restaurant_name`, `attr1 = cost_of_the_order`, `attr2 = delivery_time`, `op = <`, `threshold = mean`
  - For each restaurant, computes `a1 = mean(cost_of_the_order)` and `a2 = mean(delivery_time)`. Computes `meanA2` as the unweighted mean of those per-entity `a2` values across ALL entities (not the mean across all individual rows, since restaurants have different order counts). Sorts entities by `a1` descending (ties at 2 dp by name ascending), takes the top `k = ceil(30 / 100 * entityCount)`, and keeps those where `a2 < meanA2` (`name|a1|a2`).
- Q4 (Repeat rate): `entity = customer_id`, `period = day_of_the_week`, `value = cost_of_the_order` (unused by the repeat twist)
  - Computes the percentage of distinct `customer_id` values appearing in more than one distinct `day_of_the_week` (`Weekday` and `Weekend`), printed as one line: `repeat_rate|value`.
- Note on `rating` ("Not given"): We ignore `rating` completely (it is not named in `submission.json`). In our dataset file, 736 of 1,898 rows (38.8%) have `"Not given"`. Ignoring `rating` avoids dropping nearly 40% of valid orders or skewing metrics toward rated orders, and ensures unrated rows are never rejected or printed as a non-standard data-quality line.

## 3. Packages & Dependency Direction

- `a2.model`: Defines the immutable domain types (`Order`, `DataQualitySummary`, `ParseError` ADT, Scala 3 `enum ParseErrorKind`, `ReportCell` / `ReportSection`), plus the single shared 2-decimal rounding helper `Rounding.round2dp` so analysis tie-breaking and report printing always agree. Imports nothing from other packages.
- `a2.io`: Reads the CSV file safely with `scala.util.Using`, parses RFC 4180 records in an immutable `foldLeft` with `ParseState`/`QuoteState` (handling commas, `""` escaped quotes, and embedded line breaks inside quoted fields, storing a `\r\n` line break inside quotes as `\n` even when the file uses `\r\n` while keeping the raw record text used for duplicate checks unchanged) while skipping blank lines, validates each record into `Either[ParseError, Order]` in an immutable `foldLeft` with `LoadState`, checks for exact whole-record duplicates against earlier accepted records, and returns `(Vector[Order], DataQualitySummary)`.
- `a2.analysis`: Contains the `Analysis[R]` trait, generic helpers with context bounds, the Q1-Q4 implementations, and the D1 `Query[-A, +B]` API. Does no string or number formatting and imports only `a2.model`.
- `a2.report`: Owns all text and number formatting. Prints `DataQualitySummary` (`read`, `accepted`, `rejected`, and one line per error kind iterating over `ParseErrorKind.values`) and renders any `ReportSection` with `== <id> ==` headers and pipe-delimited lines using `Rounding.round2dp` for `Decimal` cells. Imports only `a2.model`.
- `a2.Main`: Wires the layers together by loading records via `a2.io`, executing the `List[Analysis[?]]` (where Q1-Q3 run directly through the D1 `Query` API so no extra D1 block is printed to stdout), and printing only the five required sections via `a2.report`.

Layer rule: `a2.analysis` imports nothing from `a2.io` or `a2.report`.

## 4. Data Model & ParseError ADT (`a2.model`)

- Row case class: `Order`
  Only stores the 6 columns named in `submission.json` so ignored columns (`order_id`, `rating`, `food_preparation_time`) are never validated and can never cause a row to be rejected. Entities and groups are text (`String`) stored trimmed of leading/trailing whitespace (e.g. `"Bubby's "` -> `"Bubby's"`), while duplicate detection compares the exact untrimmed raw record text; numeric columns are parsed as `Double` (so values like `24.0` for `delivery_time` pass):
  - `customerId: String` (`customer_id`, text)
  - `restaurantName: String` (`restaurant_name`, text)
  - `cuisineType: String` (`cuisine_type`, text)
  - `dayOfWeek: String` (`day_of_the_week`, text)
  - `costOfOrder: Double` (`cost_of_the_order`, numeric)
  - `deliveryTime: Double` (`delivery_time`, numeric)

- Shared rounding & report types:
  - `Rounding.round2dp(value: Double | BigDecimal): BigDecimal` (in its own `Rounding.scala`) - rounds a `BigDecimal` directly with `HALF_UP` at scale 2; converts a finite `Double` through Scala's `BigDecimal(value).setScale(2, BigDecimal.RoundingMode.HALF_UP)` (not Java's `new java.math.BigDecimal(value)`), matching standard `"%.2f"` rounding (e.g. `1.005` -> `1.01`); and returns `0.00` for non-finite `Double` inputs (`NaN`, `Infinity`) instead of throwing. Used both for Q1/Q3 tie-break keys in `a2.analysis` and for printing `Decimal` cells in `a2.report`.
  - `ReportCell` (`Text(value: String)`, `Count(value: Int)`, `Decimal(value: Double | BigDecimal)` - using `BigDecimal` for exact sums so Q1 ties don't depend on row order, and `Double` for means and rates) and `ReportSection(id: String, rows: Vector[Vector[ReportCell]])` - `id` is strictly `"Q1"`, `"Q2"`, `"Q3"`, or `"Q4"` so `a2.report` builds the exact `== Q1 ==` to `== Q4 ==` headers while keeping all formatting out of `a2.analysis`.

- Data-quality summary: `DataQualitySummary`
  - Stores only `accepted: Int` and `errorsByKind: Map[ParseErrorKind, Int]`, and derives `def rejected: Int = errorsByKind.values.sum` and `def read: Int = accepted + rejected` as methods so `accepted + rejected == read` and `rejected == errorsByKind.values.sum` hold by construction. `ParseErrorKind` is a Scala 3 `enum` declared in order (`WrongColumnCount`, `MissingField`, `BadNumber`, `DuplicateRecord`). In `a2.report`, error lines iterate over `ParseErrorKind.values` for deterministic output rather than arbitrary `Map` iteration order, and no extra counts (such as unrated orders) are printed.

- `ParseError` sealed trait: `sealed trait ParseError` (each case is scoped inside `object ParseError` and stores `recordNumber: Int` - the 1-based non-blank data record index after the header, since quoted fields can span multiple physical file lines - and `def kind: ParseErrorKind`):
  - `ParseError.WrongColumnCount(recordNumber: Int, expected: Int, actual: Int)` - record's parsed field count does not match the header's column count.
  - `ParseError.MissingField(recordNumber: Int, fieldName: String)` - any column named in `submission.json` (`restaurant_name`, `cuisine_type`, `day_of_the_week`, `customer_id`, `cost_of_the_order`, `delivery_time`) is empty after `trim`. Checked before numeric parsing so empty numeric cells report `MissingField` rather than `BadNumber`.
  - `ParseError.BadNumber(recordNumber: Int, fieldName: String, rawValue: String)` - any column listed in `numericColumns` (`cost_of_the_order`, `delivery_time`) fails `raw.trim.toDoubleOption.filter(_.isFinite)`. No extra domain-bound checks (such as negative values or integer-only delivery times) are applied.
  - `ParseError.DuplicateRecord(recordNumber: Int)` - the record's whole raw text is identical to an earlier accepted record (rejected records are not added to the seen set).

## 5. Polymorphism Plan

- Subtype polymorphism: Define `trait Analysis[R]` in `a2.analysis` with `def id: String` (strictly `"Q1"`..`"Q4"`), `def run(orders: Seq[Order]): R`, and `def toRows(result: R): Vector[Vector[ReportCell]]`, plus a concrete `def execute(orders: Seq[Order]): ReportSection = ReportSection(id, toRows(run(orders)))`. Q1 (`TopNAnalysis` returning `Vector[RankedRow]`), Q2 (`GroupMeanAnalysis` returning `Vector[(String, Double)]`), Q3 (`TopPercentConditionAnalysis` returning `Vector[EntityMetrics]`), and Q4 (`RepeatRateAnalysis` returning `Double`) each extend `Analysis[R]` and return raw typed `ReportCell` values (no string formatting in `a2.analysis`). `Main` holds them in `List[Analysis[?]]` and `a2.report` renders any `ReportSection` generically, so adding a fifth analysis requires only one new file and one list entry in `Main` with no edits to `a2.model` or `a2.report`.

- Parametric polymorphism: Write generic helpers in `a2.analysis.Stats` with sensible context bounds:
  - `topN[A, K: Ordering](items: Seq[A], n: Int)(sortKey: A => K): Vector[A]` and `topPercent[A, K: Ordering](items: Seq[A], percent: Double)(sortKey: A => K): Vector[A]` (delegating to `topN` with `math.ceil(percent / 100.0 * items.size).toInt`) - the `K: Ordering` context bound constrains the sort key to any orderable type (e.g. `(Rounding.round2dp(value), name)` with `Ordering.Tuple2(Ordering.BigDecimal.reverse, Ordering.String)` for 2-dp descending with ascending name tie-break); reused by Q1 (`N = 4`) and Q3 (`P = 30%`).
  - `sumBy[A, N: Numeric](items: Seq[A])(extract: A => N): N` and `meanBy[A, N: Numeric](items: Seq[A])(extract: A => N): Double` - the `N: Numeric` context bound constrains extracted metrics to numeric types supporting addition and conversion to `Double`. `sumBy` uses an immutable `foldLeft` and is called by Q1 with each cost converted to `BigDecimal` (`o => BigDecimal(o.costOfOrder)`); `meanBy` converts finite extracted values through `Double` into `BigDecimal` before reusing `sumBy` and dividing in decimal precision (preventing `Int` overflow, row-order float drift, and equal-threshold inaccuracies), falls back to `Double` for non-finite inputs, and returns `0.0` for empty input; reused by Q2 (`meanBy`) and Q3 (`meanBy` for per-entity `a1`, per-entity `a2`, and the all-entity `meanA2`).
  - `groupAggregate[A, K, V](items: Seq[A])(key: A => K)(agg: Seq[A] => V): Map[K, V]` - reused by Q1, Q2, and Q3 (via the `Query.groupAggregate` base query delegating to `Stats.groupAggregate`) as well as Q4 directly (grouping by `customerId` to count distinct periods).

## 6. Distinction Challenge (D1)

`Query[-A, +B]` lives in `a2.analysis` (importing only `a2.model`) and represents a composable collection transform `def run(input: Seq[A]): Seq[B]`, with core combinators `map[C](f: B => C): Query[A, C]`, `filter(p: B => Boolean): Query[A, B]`, and `andThen[C](next: Query[B, C]): Query[A, C]`, alongside base query factories on `object Query`: `groupAggregate[A, K, V](key: A => K)(agg: Seq[A] => V): Query[A, (K, V)]` (always returning `(K, V)` pairs by delegating to `Stats.groupAggregate`), `sortBy`, `topN`, `topPercent`, and `attachContext[A, C](compute: Seq[A] => C): Query[A, (A, C)]`. Q1 chains `Query.groupAggregate(_.restaurantName)(os => Stats.sumBy(os)(o => BigDecimal(o.costOfOrder)))` -> `andThen(Query.topN(4)((Rounding.round2dp(total), name)))` (with `Ordering.Tuple2(Ordering.BigDecimal.reverse, Ordering.String)`), and Q2 chains `Query.groupAggregate(_.cuisineType)(os => Stats.meanBy(os)(_.costOfOrder))` -> `andThen(Query.sortBy(_._1))`. For Q3, `Query.groupAggregate(_.restaurantName)(os => (Stats.meanBy(os)(_.costOfOrder), Stats.meanBy(os)(_.deliveryTime)))` -> `map { case (name, (a1, a2)) => EntityMetrics(name, a1, a2) }` -> `andThen(Query.attachContext(es => Stats.meanBy(es)(_.a2)))` attaches the all-entity `meanA2` to every restaurant before slicing, then chains `andThen(Query.topPercent(30.0)((Rounding.round2dp(e.a1), e.name)))` -> `filter { case (e, meanA2) => e.a2 < meanA2 }` -> `map(_._1)` so `filter` evaluates each item cleanly one at a time. `QuerySuite` verifies both `-A` contravariance and `+B` covariance directly, including a `compileErrors` test proving that an invariant `PlainQuery[A, B]` fails to compile on the same assignments.
