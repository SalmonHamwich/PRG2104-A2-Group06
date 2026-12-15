package a2

import a2.io.CsvLoader
import a2.analysis.{RepeatRateAnalysis, TopNAnalysis, RankedRow, GroupMeanAnalysis, TopPercentConditionAnalysis, EntityMetrics}

class FixtureAnalysisSuite extends munit.FunSuite:
  // ai-assisted: #13 (T)
  private val fixture = "src/test/resources/fixtures/analysis.csv"

  test("Q1 ranks the top four restaurants from a CSV fixture") {
    CsvLoader.load(fixture) match
      case Right((orders, _)) =>
        val actual = TopNAnalysis.run(orders)

        val expected: Vector[RankedRow] = Vector(
          RankedRow(1, "Alpha", 60.00), // 40 + 20
          RankedRow(2, "Delta", 60.00), // 35 + 25
          RankedRow(3, "Beta", 40.00),  // 25 + 15
          RankedRow(4, "Gamma", 30.00)  // 30
        )
        // Alpha and Delta have equal highest values, Alpha ranked first in alphabetical order
        // Echo excluded from the ranking as it has the lowest value
        assertEquals(actual, expected)

      case Left(message) =>
        fail(message)
  }


  test("Q2 calculates the average order cost for each cuisine from a CSV fixture") {
    CsvLoader.load(fixture) match
      case Right((orders, _)) =>
        val actual = GroupMeanAnalysis.run(orders)

        // Cuisine names are sorted in alphabetical order
        assertEquals(actual.map(_._1), Vector("Chinese", "Italian", "Japanese"))

        // Chinese: (25 + 15 + 10) / 3 = 50/3.
        assertEqualsDouble(actual(0)._2, 50.0/3, 1e-12)

        // Italian: (40 + 20 + 30) / 3 = 30.
        assertEqualsDouble(actual(1)._2, 30, 1e-12)

        // Japanese: (35 + 25) / 2 = 30.
        assertEqualsDouble(actual(2)._2, 30, 1e-12)

      case Left(message) =>
        fail(message)
  }


  test("Q3 selects high-cost restaurants with below-average delivery time from a CSV fixture") {
    CsvLoader.load(fixture) match
      case Right((orders, _)) =>
        val actual = TopPercentConditionAnalysis.run(orders)

        val expected: Vector[EntityMetrics] = Vector(
          EntityMetrics("Alpha", 30, 12),
          EntityMetrics("Delta", 30, 22)
        )

        // Mean cost: Alpha- 30, Beta- 20, Gamma- 30, Delta- 30, Echo- 10
        // Mean delivery time: Alpha- 12, Beta- 30, Gamma- 18, Delta- 22, Echo- 40
        // Threshold: (12 + 30 + 18 + 22 + 40) / 5 = 24.4
        // Top 30% calculation: 30/100 * 5 = 1.5 = 2 (ceil)
        // Alpha, Delta, Gamma have equal highest mean cost, choose two of them in alphabetical order
        // Both selected restaurants have mean delivery times below the threshold
        assertEquals(actual, expected)

      case Left(message) =>
        fail(message)
  }

  test("Q4 calculates repeat rate from a CSV fixture") {
    CsvLoader.load(fixture) match
      case Right((orders, _)) =>
        val actual = RepeatRateAnalysis.run(orders)

        val expected: Double = 40.0
        // 2 out of 5 distinct customers ordered in both periods(weekday and weekend)
        // Repeat rate = (2 / 5) * 100 = 40%
        assertEquals(actual, expected)

      case Left(message) =>
        fail(message)
  }


  test("accepts all valid records from a clean CSV fixture") {
    CsvLoader.load(fixture) match
      case Right((orders, summary)) =>

        // 8 data rows, excluding the header
        assertEquals(summary.read, 8)
        assertEquals(summary.accepted, 8)
        assertEquals(summary.rejected, 0)
        assertEquals(orders.size, 8)

      case Left(message) =>
        fail(message)
  }

