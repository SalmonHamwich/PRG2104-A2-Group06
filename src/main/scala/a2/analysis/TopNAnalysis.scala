package a2.analysis

import a2.model.{Order, ReportCell, Rounding}
import a2.model.ReportCell.{Count, Decimal, Text}

// COMPLETE FLOW:
// 1. Group accepted orders by restaurant.
// 2. Add each restaurant's order costs.
// 3. Sort restaurants by total, highest first.
// 4. When totals are equal at two decimal places, sort those restaurants by name.
// 5. Keep up to four restaurants and give them ranks starting at 1.

// ai-assisted: #14 (R)
/** A restaurant's one-based rank, name, and total order cost for Q1. */
final case class RankedRow(rank: Int, name: String, value: BigDecimal)

// ai-assisted: #1 (E)
/** Q1 ranks restaurants by total order cost and returns up to four. */
object TopNAnalysis extends Analysis[Vector[RankedRow]]:
  private val RestaurantLimit = 4

  /** The Q1 report section identifier. */
  override val id: String = "Q1"

  // ai-assisted: #24 (R)
  // ai-assisted: #6 (E)
  private val query =
    Query.groupAggregate((order: Order) => order.restaurantName) { orders =>
      // Convert each accepted price to BigDecimal before summing via the generic Stats.sumBy helper.
      Stats.sumBy(orders)(order => BigDecimal(order.costOfOrder))
    }.andThen(
      Query.topN[(String, BigDecimal), (BigDecimal, String)](RestaurantLimit) {
        case (name, total) => (Rounding.round2dp(total), name)
      }(using Ordering.Tuple2(Ordering.BigDecimal.reverse, Ordering.String))
    )

  // ai-assisted: #6 (E)
  /** Returns the ranked restaurants, breaking ties at two decimal places by name. */
  override def run(orders: Seq[Order]): Vector[RankedRow] =
    // 1. query.run(orders) calculates totals, sorts, and keeps up to four restaurants.
    // 2. .iterator allows those results to be processed one at a time.
    // 3. .zipWithIndex pairs each result with its position, starting at 0.
    // 4. .map converts each pair into a RankedRow with consecutive ranks starting at 1.
    // 5. .toVector collects those ranked rows.
    query.run(orders).iterator.zipWithIndex.map { case ((name, value), index) =>
      RankedRow(index + 1, name, value)
    }.toVector

  // ai-assisted: #14 (R)
  /** Converts the result into rank, restaurant name, and total cost cells. */
  override def toRows(result: Vector[RankedRow]): Vector[Vector[ReportCell]] =
    // FORMAT: Count(rank) | Text(name) | Decimal(total)
    // 1. Visit each RankedRow in rank order.
    // 2. Build one inner vector with cells for its rank, restaurant name, and original total.
    // 3. The outer vector contains one report row per restaurant.
    result.map(row => Vector(Count(row.rank), Text(row.name), Decimal(row.value)))
