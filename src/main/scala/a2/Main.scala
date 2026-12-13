package a2

import a2.analysis.{Analysis, GroupMeanAnalysis, RepeatRateAnalysis, TopNAnalysis, TopPercentConditionAnalysis}
import a2.model.{Order, ReportSection}
import a2.io.CsvLoader
import a2.report.ReportRenderer

/** Coordinates the analyses in the order required by the report. */
private[a2] object Main:
  /** Each analysis computes its own result type and exposes it through execute. */
  val analyses: List[Analysis[?]] =
    List(TopNAnalysis, GroupMeanAnalysis, TopPercentConditionAnalysis, RepeatRateAnalysis)

  /** Runs all four analyses on the same accepted orders and returns their report sections. */
  def sectionsFor(orders: Seq[Order]): List[ReportSection] =
    analyses.map(_.execute(orders))

/** Entry point: `sbt "run <file>"`; with no argument reads data/dataset.csv.
  * Print ONLY the five sections to standard output (see brief, Section 1.4). */
@main def analyse(args: String*): Unit =
  val path = args.headOption.getOrElse("data/dataset.csv")
  Console.err.println(s"Reading $path")
  CsvLoader.load(path) match
    case Right((orders, summary)) =>
      ReportRenderer.printReport(summary, Main.sectionsFor(orders))
    case Left(message) =>
      Console.err.println(s"Could not load $path: $message")
      sys.exit(1)
