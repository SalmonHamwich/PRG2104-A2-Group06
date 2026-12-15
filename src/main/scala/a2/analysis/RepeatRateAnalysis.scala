package a2.analysis

import a2.model.{Order, ReportCell}
import a2.model.ReportCell.{Decimal, Text}

/** Q4 measures how many distinct customers ordered in more than one day category. */
object RepeatRateAnalysis extends Analysis[Double]:
  private val PercentScale = 100.0

  /** The Q4 report section identifier. */
  override val id: String = "Q4"

  /** Returns the repeat customer percentage, or `0.0` when there are no customers. */
  override def run(orders: Seq[Order]): Double =
    val periodCounts = Stats.groupAggregate(orders)(_.customerId) { customerOrders =>
      customerOrders.iterator.map(_.dayOfWeek).toSet.size
    }

    if periodCounts.isEmpty then 0.0
    else periodCounts.valuesIterator.count(_ > 1) * PercentScale / periodCounts.size

  /** Returns one row containing the `repeat_rate` label and the computed percentage. */
  override def toRows(result: Double): Vector[Vector[ReportCell]] =
    Vector(Vector(Text("repeat_rate"), Decimal(result)))
