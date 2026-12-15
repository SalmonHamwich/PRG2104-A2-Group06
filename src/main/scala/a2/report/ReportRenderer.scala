package a2.report

import a2.model.{DataQualitySummary, ParseErrorKind, ReportCell, ReportSection, Rounding}

/** Prints the data-quality summary and ordered analysis sections to standard output. */
object ReportRenderer:
  /** Prints the counts first, followed by each section's header and pipe-delimited rows.
    *
    * @param summary  accepted count and rejection counts by kind
    * @param sections Q1–Q4 sections, printed in the given order
    */
  def printReport(summary: DataQualitySummary, sections: Seq[ReportSection]): Unit =
    println("== DATA QUALITY ==")
    println(s"read|${summary.read}")
    println(s"accepted|${summary.accepted}")
    println(s"rejected|${summary.rejected}")
    ParseErrorKind.values.foreach(kind => println(s"$kind|${summary.countOf(kind)}"))

    sections.foreach { section =>
      println(s"== ${section.id} ==")
      section.rows.foreach(row => println(row.iterator.map(formatCell).mkString("|")))
    }

  private def formatCell(cell: ReportCell): String = cell match
    case ReportCell.Text(value)    => value
    case ReportCell.Count(value)   => value.toString
    case ReportCell.Decimal(value) => Rounding.round2dp(value).bigDecimal.toPlainString