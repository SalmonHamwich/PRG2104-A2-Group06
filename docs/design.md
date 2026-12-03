# Design (write before your first AI prompt)

Date: 4/12/2026

1. Group Setup
Group Number: 6
Dataset: #4 - NYC Restaurants - Food Ordering & Delivery
Group Parameters: N = 4, AGG = mean, P = 30%, Q4 twist = repeat
Distinction Challenge: D1 - Composable query API

2. Q1-Q4 Column Choices
Q1 (Top 4): entity = restaurant_name, metric = cost_of_the_order, agg = sum
Groups accepted rows by restaurant_name, sums cost_of_the_order, sorts descending (ties equal at 2 decimal places ordered by name ascending), and outputs the top 4 as rank|name|value.
Q2 (Mean per group): group = cuisine_type, value = cost_of_the_order
Groups accepted rows by cuisine_type, calculates the mean of cost_of_the_order, and sorts by key ascending (key|value).
Q3 (Top 30% + condition): entity = restaurant_name, attr1 = cost_of_the_order, attr2 = delivery_time, op = <, threshold = mean
For each restaurant, computes a1 = mean(cost_of_the_order) and a2 = mean(delivery_time). Sorts by a1 descending (ties at 2 dp by name ascending), takes the top k = ceil(30/100 * number of restaurants), and keeps those where a2 < mean(a2 over all restaurants) (name|a1|a2).
Q4 (Repeat rate): entity = customer_id, period = day_of_the_week, value = cost_of_the_order (unused by the repeat twist)
Computes the percentage of distinct customer_id values that appear in more than one distinct day_of_the_week (Weekday and Weekend), printed as one line: repeat_rate|value.
Note on rating ("Not given"): We ignore rating in Q1-Q4 and parse it as Option[Int] ("Not given" -> None, "3"-"5" -> Some(n)). Out of 1,898 rows, 736 (38.8%) have "Not given". Treating "Not given" as a parse error would drop almost 40% of valid orders, and using rating in Q1-Q4 would exclude unrated orders and skew the results. Keeping it as Option[Int] preserves all valid rows while Q1-Q4 run on complete numeric columns.

3. Packages & Dependency Direction
a2.model: Holds the immutable domain types (Order, DataQualitySummary, ParseError ADT, and AnalysisResult types) with no dependencies on other packages.
a2.io: Reads the CSV file, parses each line into Either[ParseError, Order], checks for duplicate order_ids, and returns the accepted Vector[Order] plus a DataQualitySummary.
a2.analysis: Contains the Analysis trait, generic aggregation and ranking helpers, Q1-Q4 implementations, and the D1 Query[-A, +B] API. Imports only a2.model.
a2.report: Formats DataQualitySummary and AnalysisResult values into the required pipe-delimited output (rank|name|value, key|value, name|a1|a2, repeat_rate|value). Imports only a2.model.
a2.Main: Wires the layers together by loading data through a2.io, running Q1-Q4 (and the D1 query pipelines) through a2.analysis, and printing output through a2.report.

Layer rule: a2.analysis imports nothing from a2.io or a2.report.

4. Data Model & ParseError ADT (a2.model)

Row case class: Order

orderId: Int
customerId: Int
restaurantName: String
cuisineType: String
costOfOrder: Double
dayOfWeek: String
rating: Option[Int] ("Not given" -> None, numeric "3"-"5" -> Some(n))
foodPrepTime: Int
deliveryTime: Int

Data-quality summary: DataQualitySummary

Stores totalRows: Int, acceptedRows: Int, rejectedRows: Int, unratedOrders: Int (accepted rows where rating is None), duplicateCount: Int, and errorsByKind: Map[String, Int] (count per ParseError type).

ParseError sealed trait: sealed trait ParseError (each case stores lineNumber: Int)

WrongColumnCount(lineNumber: Int, expected: Int, actual: Int) - row does not have 9 columns.
MissingField(lineNumber: Int, fieldName: String) - a required text field (restaurant_name, cuisine_type, day_of_the_week) is empty or blank.
InvalidNumber(lineNumber: Int, fieldName: String, rawValue: String) - a numeric field (order_id, customer_id, cost_of_the_order, food_preparation_time, delivery_time, or a non-"Not given" rating) fails to parse or is out of valid bounds (e.g. negative cost/time).
DuplicateOrderId(lineNumber: Int, orderId: Int) - an order_id was already seen on an earlier accepted row.

5. Polymorphism Plan

Subtype polymorphism: Define trait Analysis in a2.analysis with def id: String, def title: String, and def run(orders: Seq[Order]): AnalysisResult. Q1 (TopNAnalysis), Q2 (GroupMeanAnalysis), Q3 (TopPercentConditionAnalysis), and Q4 (RepeatRateAnalysis) each extend Analysis, so Main can keep them in a List[Analysis] and run/format all four uniformly without switching on concrete types.

Parametric polymorphism: Write generic helpers in a2.analysis.Stats:

groupAggregate[A, K, V](items: Seq[A])(key: A => K)(agg: Seq[A] => V): Map[K, V] - reused by Q1, Q2, Q3, and Q4 (grouping orders by restaurant, cuisine, or customer to compute sums, means, mean pairs, or distinct period sets).
takeTopN[A](items: Seq[A], n: Int)(metric: A => Double, name: A => String): Vector[A] and takeTopPercent[A](items: Seq[A], percent: Double)(metric: A => Double, name: A => String): Vector[A] - sorts descending by metric rounded to 2 dp with ties broken by name ascending; reused by Q1 (N = 4) and Q3 (k = ceil(0.30 * entities)).
meanOf[A](items: Seq[A])(extract: A => Double): Double - reused by Q2 (mean order cost per cuisine) and Q3 (per-restaurant a1, a2, and the mean of a2 across all entities).

6. Distinction Challenge (D1)

Query[-A, +B] lives in a2.analysis (importing only a2.model) and wraps a composable collection transformation def run(input: Seq[A]): Seq[B]. Its map[C](f: B => C): Query[A, C], filter(p: B => Boolean): Query[A, B], and andThen[C](next: Query[B, C]): Query[A, C] methods respect -A, +B variance so smaller query steps can be chained cleanly. Q1-Q3 are re-expressed as composed pipelines: Q1 chains groupBy(_.restaurantName) -> map (sum cost) -> andThen(topN2dp(4)), Q2 chains groupBy(_.cuisineType) -> map (mean cost) -> andThen(sortByKeyAsc), and Q3 chains groupBy(_.restaurantName) -> map (per-restaurant a1 and a2) -> andThen (compute all-entity mean of a2, sort by a1 descending with 2 dp tie-break, take top ceil(0.30 * n)) -> filter (a2 < meanA2).
