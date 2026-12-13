package a2

import a2.model.{DataQualitySummary, ParseErrorKind, ReportSection}
import a2.model.ReportCell.{Count, Decimal, Text}
import a2.report.ReportRenderer
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets.UTF_8

class ReportRendererSuite extends munit.FunSuite:
  test("prints quality counts, empty sections, integer ranks and two-decimal values in order") {
    val summary = DataQualitySummary(2, Map(ParseErrorKind.MissingField -> 1))
    val sections = List(
      ReportSection("Q1", Vector(Vector(Count(1), Text("Cafe, East"), Decimal(1.005)))),
      ReportSection("Q2", Vector.empty),
      ReportSection("Q3", Vector.empty),
      ReportSection("Q4", Vector(Vector(Text("repeat_rate"), Decimal(50.0))))
    )
    val output = new ByteArrayOutputStream()
    Console.withOut(output) { ReportRenderer.printReport(summary, sections) }

    // Two accepted plus one missing-field rejection gives three records read.
    // The shared rounding rule prints 1.005 as 1.01 and pads 50 to 50.00.
    assertEquals(output.toString(UTF_8).linesIterator.toList, List(
      "== DATA QUALITY ==", "read|3", "accepted|2", "rejected|1",
      "WrongColumnCount|0", "MissingField|1", "BadNumber|0", "DuplicateRecord|0",
      "== Q1 ==", "1|Cafe, East|1.01", "== Q2 ==", "== Q3 ==",
      "== Q4 ==", "repeat_rate|50.00"
    ))
  }
