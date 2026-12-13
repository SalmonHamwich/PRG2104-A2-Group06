package a2

import a2.io.CsvLoader
import a2.model.{DataQualitySummary, Order, ParseErrorKind}

class CsvLoaderSuite extends munit.FunSuite:
  // ai-assisted: #13 (T)
  private val fixture = "src/test/resources/fixtures/loader-mixed.csv"

  test("reads reordered columns, quoted commas, escaped quotes and embedded newlines") {
    // Three distinct raw records are valid. The two Fern records differ in an ignored field.
    val fern = Order("2", "Fern", "Korean", "Weekend", 5.0, 30.0)
    val expected = Vector(Order("1", "Cafe, \"East\"\nAnnex", "Italian", "Weekday", 10.0, 15.0), fern, fern)
    assertEquals(CsvLoader.load(fixture).map(_._1), Right(expected))
  }

  test("counts malformed rows and only marks duplicates of accepted records") {
    // One short row, one missing cost, two invalid costs and one duplicated accepted row.
    val counts = Map(
      ParseErrorKind.WrongColumnCount -> 1, ParseErrorKind.MissingField -> 1,
      ParseErrorKind.BadNumber -> 2, ParseErrorKind.DuplicateRecord -> 1
    )
    assertEquals(CsvLoader.load(fixture).map(_._2), Right(DataQualitySummary(3, counts)))
  }
