package a2

import a2.io.CsvLoader
import a2.model.{DataQualitySummary, Order, ParseErrorKind}
import java.nio.charset.StandardCharsets
import java.nio.file.{Files, Path}

class CsvLoaderSuite extends munit.FunSuite:
  // ai-assisted: #13 (T)
  private val mixedFixture = "src/test/resources/fixtures/loader-mixed.csv"
  // ai-assisted: #29 (T)
  private val edgeFixture = "src/test/resources/fixtures/loader-edge.csv"

  private val tempCsv = FunFixture[Path](
    setup = _ => Files.createTempFile("a2-crlf-", ".csv"),
    teardown = path =>
      Files.deleteIfExists(path)
      ()
  )

  test("reads reordered columns, quoted commas, escaped quotes and embedded newlines") {
    // loader-mixed.csv (header has 7 columns, blank line after record 1 is skipped):
    //   Record 1: "Cafe, ""East""\nAnnex",10,15,Italian,Weekday,1,Not given -> accepted (quoted comma, "" -> ", embedded \n, ignored rating)
    //   Record 2: identical raw text to Record 1                            -> rejected (DuplicateRecord)
    //   Record 3: Fern,5,30,Korean,Weekend,2,                               -> accepted (trailing empty ignored rating)
    //   Record 4: Fern,5,30,Korean,Weekend,2,4                              -> accepted (raw text differs in ignored rating, so not a duplicate)
    //   Records 5-8: malformed rows                                         -> rejected
    // Expected accepted orders (3): Cafe/Annex, Fern, Fern.
    val fern = Order("2", "Fern", "Korean", "Weekend", 5.0, 30.0)
    val expected = Vector(Order("1", "Cafe, \"East\"\nAnnex", "Italian", "Weekday", 10.0, 15.0), fern, fern)
    assertEquals(CsvLoader.load(mixedFixture).map(_._1), Right(expected))
  }

  test("counts malformed rows and only marks duplicates of accepted records") {
    // loader-mixed.csv record-by-record counts (blank line skipped, not counted):
    //   Record 1: Cafe/Annex                   -> accepted (#1)
    //   Record 2: exact copy of Record 1       -> DuplicateRecord (#1)
    //   Record 3: Fern (blank rating)          -> accepted (#2)
    //   Record 4: Fern (rating = 4)            -> accepted (#3)
    //   Record 5: Short,5,30 (3 cols vs 7)     -> WrongColumnCount (#1)
    //   Record 6: Missing,,25,... (empty cost) -> MissingField (#1)
    //   Record 7: Bad,NaN,25,...               -> BadNumber (#1)
    //   Record 8: Bad,NaN,25,...               -> BadNumber (#2; NOT DuplicateRecord because Record 7 was rejected)
    // Totals: accepted = 3, rejected = 1 + 1 + 2 + 1 = 5, read = 3 + 5 = 8.
    val counts = Map(
      ParseErrorKind.WrongColumnCount -> 1, ParseErrorKind.MissingField -> 1,
      ParseErrorKind.BadNumber -> 2, ParseErrorKind.DuplicateRecord -> 1
    )
    val expectedSummary = DataQualitySummary(3, counts)
    assertEquals(expectedSummary.read, 8)
    assertEquals(expectedSummary.rejected, 5)
    assertEquals(CsvLoader.load(mixedFixture).map(_._2), Right(expectedSummary))
  }

  test("skips whitespace lines, trims text, keeps non-ASCII names and rejects extra/blank/non-finite rows") {
    // loader-edge.csv (header has 7 real columns; whitespace-only line "   " is skipped and not counted):
    //   Record 1: 101,501,Bubby's ,American,24.25,Weekend,28.0             -> accepted (#1; trailing space trimmed to "Bubby's", 28.0 passes)
    //   Record 2: 102,502,CafÌ© China,Chinese,15.57,Weekday,23             -> accepted (#2; non-ASCII UTF-8 name preserved unchanged)
    //   Record 3: 103,503,Extra Cols,...,20,bonus1,bonus2 (9 cols vs 7)    -> WrongColumnCount (#1)
    //   Record 4: 104,504,   ,Mexican,14.50,Weekend,22 (blank name)        -> MissingField (#1)
    //   Record 5: 105,505,Bad Delivery,Thai,18.00,Weekend,Infinity         -> BadNumber (#1; non-finite delivery_time)
    // Totals: accepted = 2, rejected = 1 + 1 + 1 = 3, read = 2 + 3 = 5.
    val expectedOrders = Vector(
      Order("501", "Bubby's", "American", "Weekend", 24.25, 28.0),
      Order("502", "CafÌ© China", "Chinese", "Weekday", 15.57, 23.0)
    )
    val expectedSummary = DataQualitySummary(
      accepted = 2,
      errorsByKind = Map(
        ParseErrorKind.WrongColumnCount -> 1,
        ParseErrorKind.MissingField -> 1,
        ParseErrorKind.BadNumber -> 1
      )
    )
    assertEquals(expectedSummary.read, 5)
    assertEquals(expectedSummary.rejected, 3)
    assertEquals(CsvLoader.load(edgeFixture), Right((expectedOrders, expectedSummary)))
  }

  tempCsv.test("normalizes CRLF line endings both between records and inside quoted fields") { tempFile =>
    val csv =
      "customer_id,restaurant_name,cuisine_type,day_of_the_week,cost_of_the_order,delivery_time\r\n" +
        "1,\"Cafe, \"\"East\"\"\r\nAnnex\",Italian,Weekday,10.0,15.0\r\n" +
        "2,Fern,Korean,Weekend,5.0,30.0\r\n"

    Files.writeString(tempFile, csv, StandardCharsets.UTF_8)

    // Two valid CRLF records; the embedded "\r\n" inside the quoted restaurant name normalizes to "\n".
    // Totals: accepted = 2, rejected = 0, read = 2.
    val expectedOrders = Vector(
      Order("1", "Cafe, \"East\"\nAnnex", "Italian", "Weekday", 10.0, 15.0),
      Order("2", "Fern", "Korean", "Weekend", 5.0, 30.0)
    )
    val expectedSummary = DataQualitySummary(accepted = 2, errorsByKind = Map.empty)
    assertEquals(CsvLoader.load(tempFile.toString), Right((expectedOrders, expectedSummary)))
  }