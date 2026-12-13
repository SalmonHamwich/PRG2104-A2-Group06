package a2.analysis

import a2.model.{Order, ReportCell}
import a2.model.ReportCell.{Decimal, Text}

/** Q2 computes the mean order cost for each cuisine. */
object GroupMeanAnalysis extends Analysis[Vector[(String, Double)]]:
  /** The Q2 report section identifier. */
  override val id: String = "Q2"

  private val query =
    Query.groupAggregate((order: Order) => order.cuisineType)(orders => Stats.meanBy(orders)(_.costOfOrder))
      .andThen(Query.sortBy[(String, Double), String](_._1))
  /**
   * 1. (order: Order) => order.cuisineType reads one order’s cuisine. That value determines its group.
   * 2. Query.groupAggregate puts orders with matching cuisines together.
   * 3. orders => Stats.meanBy(orders)(_.costOfOrder) calculates the average cost for each group.
   * 4. Each group produces a tuple containing its cuisine name and average.
   * 5. .andThen(...) passes those tuples into the sorting query.
   * 6. Query.sortBy(...)(_._1) sorts them by cuisine name.
   *  */

  /** Returns cuisine and mean cost pairs in ascending cuisine order. */
  override def run(orders: Seq[Order]): Vector[(String, Double)] =
    query.run(orders).toVector
  /** 
   * 1. query.run(orders) groups the accepted orders by cuisine, calculates each group’s mean cost and sorts the results by cuisine name.
   * 2. .toVector ensures the returned collection is a Vector, matching the method’s declared return type. */

  /** Converts the result into cuisine and mean cost cells. */
  // FORMAT: cuisine|mean cost
  override def toRows(result: Vector[(String, Double)]): Vector[Vector[ReportCell]] =
    result.map { case (cuisine, meanCost) => Vector(Text(cuisine), Decimal(meanCost)) }
  /** 
   * 1. result.map visits each cuisine-and-average tuple.
   * 2. case (cuisine, meanCost) gives the tuple’s two values separate names.
   * 3. Text(cuisine) creates a cell containing the cuisine name.
   * 4. Decimal(meanCost) creates a cell containing its average cost.
   * 5. Vector(...) puts those two cells into one row.
   * 6. map collects all those rows into the outer vector. */
