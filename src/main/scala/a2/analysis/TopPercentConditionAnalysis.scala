package a2.analysis

import a2.model.{Order, ReportCell}
import a2.model.ReportCell.{Decimal, Text}

/** Q3's restaurant name, mean order cost (`a1`), and mean delivery time (`a2`). */
final case class EntityMetrics(name: String, a1: Double, a2: Double)

/** Q3 selects high-cost restaurants whose mean delivery time is below the overall restaurant mean. */
object TopPercentConditionAnalysis extends Analysis[Vector[EntityMetrics]]:
  private val TopPercentage = 30.0
  private val costThenName = Ordering.Tuple2(Ordering.BigDecimal.reverse, Ordering.String)
  private case class Candidate(name: String, meanCost: Stats.DecimalMean, meanDelivery: Stats.DecimalMean)
  /** The Q3 report section identifier. */
  override val id: String = "Q3"
  
/** 
 * 1. Group accepted orders by restaurant name.
 * 2. Calculate each restaurant’s average cost and average delivery time.
 * 3. Store those values and the cost ranking key in a Candidate.
 * 4. Calculate the mean delivery time across all restaurants.
 * 5. Attach that shared mean to every restaurant.
 * 6. Sort by average cost descending, with two-decimal ties ordered by name.
 * 7. Keep the top 30%, rounding the number of restaurants upward.
 * 8. Keep candidates whose average delivery time is below the shared mean.
 * 9. Return the qualifying restaurants as EntityMetrics.
 * 10. Convert the qualifying restaurants into report rows for Q3. */

  // ai-assisted: #7 (E)
  private val query =
  /** Start the query by grouping and averaging
   * 1. The key function reads each order’s restaurantName.
   * 2. groupAggregate gathers orders belonging to the same restaurant.
   * 3. Its aggregate function receives one restaurant’s orders as orders.
   * 4. decimalMeanBy calculates the average cost and its two-decimal ranking key.
   * 5. For delivery time, decimalMeanBy keeps the total and count for an exact comparison.
   * 6. The group result pairs the restaurant name with those averages. */
    Query.groupAggregate((order: Order) => order.restaurantName) { orders =>
      (Stats.decimalMeanBy(orders)(_.costOfOrder), Stats.decimalMeanBy(orders)(_.deliveryTime))
    }
    /** Converts the tuples into named fields.
     * 1. map receives each nested tuple.
     * 2. The case pattern gives its values the names name, meanCost and meanDelivery. 
     * 3. It creates a Candidate using those values. */
      .map { case (name, (meanCost, meanDelivery)) => Candidate(name, meanCost, meanDelivery) }
    
    /** Calculates and attaches the shared delivery threshold
     * 1. andThen passes all restaurant metrics to attachContext.
     * 2. entities refers to that entire collection.
     * 3. _.meanDelivery extracts each restaurant’s average delivery time.
     * 4. meanOfMeans gives each restaurant equal weight regardless of its order count.
     * 5. attachContext pairs the resulting shared mean with every restaurant. 
     * OUTPUT: (candidate, sharedMeanDelivery)  TYPE: (Candidate, Stats.DecimalMean) */
      .andThen(Query.attachContext[Candidate, Stats.DecimalMean] { entities =>
        Stats.meanOfMeans(entities.map(_.meanDelivery))
      })
    
    /** Rank restaurants and select the top 30%
     * 1. Read the cost key rounded directly from the decimal total and order count.
     * 2. Compare the cost keys in descending order so higher costs come first.
     * 3. Use the restaurant name to break rounded-cost ties.
     * 4. topPercent keeps ceil(30.0 / 100.0 × restaurantCount) items. */
      .andThen(Query.topPercent[(Candidate, Stats.DecimalMean), (BigDecimal, String)](TopPercentage) {
        case (candidate, _) => (candidate.meanCost.rounded, candidate.name)
      }(using costThenName))
    /** Applies the delivery condition
     * 1. Read the candidate restaurant’s own delivery average.
     * 2. Compare it with the shared threshold.
     * 3. Keep the restaurant when < returns true. */
      .filter { case (candidate, meanDelivery) => candidate.meanDelivery < meanDelivery }
    /** Return the original result type with the mean cost before rounding to cents. */
      .map { case (candidate, _) =>
        EntityMetrics(candidate.name, candidate.meanCost.value, candidate.meanDelivery.value)
      }

  /** Returns qualifying restaurants in rank order, with ties at two decimal places sorted by name. */
  /** 
   * 1. query.run(orders) performs all the stages above.
   * 2. .toVector returns the specific collection type required by this analysis. */
  override def run(orders: Seq[Order]): Vector[EntityMetrics] =
    query.run(orders).toVector

  /** Converts the result into restaurant name, mean cost, and mean delivery time cells. */
  /** 
   * 1. map visits each qualifying restaurant.
   * 2. Text(entity.name) creates its name cell.
   * 3. Decimal(entity.a1) creates its average-cost cell.
   * 4. Decimal(entity.a2) creates its average-delivery-time cell.
   * 5. The inner vector holds those three cells in order.
   * 6. The outer vector holds all the rows. */
  override def toRows(result: Vector[EntityMetrics]): Vector[Vector[ReportCell]] =
    result.map(entity => Vector(Text(entity.name), Decimal(entity.a1), Decimal(entity.a2)))
