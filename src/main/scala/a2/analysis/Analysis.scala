package a2.analysis

import a2.model.{Order, ReportCell, ReportSection}

// ai-assisted: #1 (E)
/** An analysis that computes a typed result and converts it into report rows. */
trait Analysis[R]:
  /** The identifier used in the report section header. */
  def id: String

  /** Computes the analysis result from the accepted orders. */
  def run(orders: Seq[Order]): R

  /** Converts a computed result into ordered rows of typed cells. */
  def toRows(result: R): Vector[Vector[ReportCell]]

  /** Computes the result and packages its rows for the report renderer. */
  def execute(orders: Seq[Order]): ReportSection =
    ReportSection(id, toRows(run(orders)))
