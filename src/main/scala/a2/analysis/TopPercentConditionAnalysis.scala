package a2.analysis

import a2.model.{Order, ReportCell, Rounding}
import a2.model.ReportCell.{Decimal, Text}

/** Q3's restaurant name, mean order cost (`a1`), and mean delivery time (`a2`). */
final case class EntityMetrics(name: String, a1: Double, a2: Double)

/** Q3 selects high-cost restaurants whose mean delivery time is below the overall restaurant mean. */
object TopPercentConditionAnalysis extends Analysis[Vector[EntityMetrics]]:
  private val TopPercentage = 30.0
  private val costThenName = Ordering.Tuple2(Ordering.BigDecimal.reverse, Ordering.String)

  /** The Q3 report section identifier. */
  override val id: String = "Q3"

  // COMPLETE FLOW:
  // 1. Group accepted orders by restaurant name.
  // 2. Calculate each restaurant's average cost (a1) and average delivery time (a2).
  // 3. Store those values directly in EntityMetrics.
  // 4. Calculate the unweighted mean delivery time across all restaurants.
  // 5. Attach that shared mean to every restaurant before slicing.
  // 6. Sort by average cost descending, with two-decimal ties ordered by name.
  // 7. Keep the top 30%, rounding the number of restaurants upward.
  // 8. Keep restaurants whose average delivery time is below the shared mean.
  // 9. Unwrap and return the qualifying EntityMetrics.
  // 10. Convert the qualifying restaurants into report rows for Q3.

  // ai-assisted: #7 (E)
  // ai-assisted: #25 (R)
  private val query =
    // Start the query by grouping and averaging:
    // 1. The key function reads each order's restaurantName.
    // 2. groupAggregate gathers orders belonging to the same restaurant.
    // 3. Its aggregate function receives one restaurant's orders as orders.
    // 4. Stats.meanBy calculates the average order cost (a1) and average delivery time (a2) as Doubles.
    // 5. The group result pairs the restaurant name with those two averages.
    Query.groupAggregate((order: Order) => order.restaurantName) { orders =>
      (Stats.meanBy(orders)(_.costOfOrder), Stats.meanBy(orders)(_.deliveryTime))
    }
      // Convert the tuples straight into EntityMetrics:
      // 1. map receives each nested tuple.
      // 2. The case pattern names the values name, a1, and a2.
      // 3. It constructs an EntityMetrics using those values.
      .map { case (name, (a1, a2)) => EntityMetrics(name, a1, a2) }
      // Calculate and attach the shared delivery threshold over ALL restaurants:
      // 1. andThen passes all restaurant metrics to attachContext.
      // 2. entities refers to that entire collection.
      // 3. Stats.meanBy averages the per-restaurant a2 values, giving each restaurant equal weight.
      // 4. attachContext pairs the shared mean with every restaurant: (EntityMetrics, Double).
      .andThen(Query.attachContext[EntityMetrics, Double] { entities =>
        Stats.meanBy(entities)(_.a2)
      })
      // Rank restaurants and select the top 30%:
      // 1. Round a1 to 2 decimal places using the shared Rounding.round2dp function.
      // 2. Compare cost keys in descending order so higher costs come first.
      // 3. Use the restaurant name ascending to break 2-dp ties.
      // 4. topPercent keeps ceil(30.0 / 100.0 * restaurantCount) items.
      .andThen(Query.topPercent[(EntityMetrics, Double), (BigDecimal, String)](TopPercentage) {
        case (entity, _) => (Rounding.round2dp(entity.a1), entity.name)
      }(using costThenName))
      // Apply the delivery condition:
      // 1. Read the restaurant's own mean delivery time (a2).
      // 2. Compare it against the shared all-restaurant mean (meanA2) using plain Double <.
      // 3. Keep the restaurant when a2 < meanA2.
      .filter { case (entity, meanA2) => entity.a2 < meanA2 }
      // Drop the attached threshold context and return the qualifying EntityMetrics.
      .map(_._1)

  /** Returns qualifying restaurants in rank order, with ties at two decimal places sorted by name. */
  override def run(orders: Seq[Order]): Vector[EntityMetrics] =
    // 1. query.run(orders) performs all the stages above.
    // 2. .toVector returns the specific collection type required by this analysis.
    query.run(orders).toVector

  /** Converts the result into restaurant name, mean cost, and mean delivery time cells. */
  override def toRows(result: Vector[EntityMetrics]): Vector[Vector[ReportCell]] =
    // 1. map visits each qualifying restaurant.
    // 2. Text(entity.name) creates its name cell.
    // 3. Decimal(entity.a1) creates its average-cost cell.
    // 4. Decimal(entity.a2) creates its average-delivery-time cell.
    // 5. The inner vector holds those three cells in order.
    // 6. The outer vector holds all the rows.
    result.map(entity => Vector(Text(entity.name), Decimal(entity.a1), Decimal(entity.a2)))
