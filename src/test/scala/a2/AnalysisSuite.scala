package a2

import a2.analysis.*
import a2.model.{Order, ReportSection}
import a2.model.ReportCell.{Count, Decimal, Text}

class AnalysisSuite extends munit.FunSuite:
  private def order(
      restaurant: String,
      cost: Double,
      delivery: Double = 20.0,
      cuisine: String = "Italian",
      customer: String = "1",
      day: String = "Weekday"
  ): Order = Order(customer, restaurant, cuisine, day, cost, delivery)

  test("Q1 sums orders and breaks a rounded tie at the fourth-place cutoff") {
    val orders = Vector(
      order("Juniper", 28.0),
      order("Basil", 34.004),
      order("Orchard", 36.0),
      order("Cobalt", 42.0),
      order("Juniper", 20.0),
      order("Aster", 34.003)
    )

    // Totals and 2-dp sort keys:
    // Juniper: 28 + 20 = 48.0 -> 48.00 (rank 1)
    // Cobalt:  42.0           -> 42.00 (rank 2)
    // Orchard: 36.0           -> 36.00 (rank 3)
    // Aster:   34.003         -> 34.00 (ties Basil at 34.00; Aster < Basil -> rank 4)
    // Basil:   34.004         -> 34.00 (dropped at cutoff)
    assertEquals(
      TopNAnalysis.run(orders),
      Vector(
        RankedRow(1, "Juniper", 48.0),
        RankedRow(2, "Cobalt", 42.0),
        RankedRow(3, "Orchard", 36.0),
        RankedRow(4, "Aster", 34.003)
      )
    )
  }

  test("Q1 ranks both restaurants alphabetically when their totals round to the same cent") {
    val orders = Vector(order("Willow", 12.351), order("Cedar", 12.349))

    // Both totals round to 12.35, so Cedar takes rank 1 and Willow takes rank 2.
    assertEquals(
      TopNAnalysis.run(orders),
      Vector(RankedRow(1, "Cedar", 12.349), RankedRow(2, "Willow", 12.351))
    )
  }

  test("Q1 keeps Alpha at the fourth-place cutoff in every order of its four prices") {
    val alpha = Vector(23.565, 11.62, 10.59, 8.85).map(price => order("Alpha", price))
    val others = Vector(order("First", 90), order("Second", 80), order("Third", 70), order("Bravo", 54.625))

    // Both totals are 54.625, so both rank at 54.63. Alpha wins the last place by name.
    for rows <- alpha.permutations do
      val ranked = TopNAnalysis.run(others ++ rows)
      assertEquals(ranked.map(_.name), Vector("First", "Second", "Third", "Alpha"))
      assertEquals(ranked.last.value, BigDecimal("54.625"))
  }

  test("Q1 reports the available restaurant when there are fewer than four") {
    // There is one restaurant with 2.50 + 4.25 = 6.75, so it takes rank 1.
    assertEquals(
      TopNAnalysis.execute(List(order("Fern", 2.5), order("Fern", 4.25))),
      ReportSection("Q1", Vector(Vector(Count(1), Text("Fern"), Decimal(6.75))))
    )
  }

  test("Q2 averages orders within each cuisine and sorts the keys") {
    val orders = Vector(
      order("Fern", 5.0, cuisine = "Korean"),
      order("Aster", 4.0),
      order("Basil", 9.0),
      order("Fern", 10.0, cuisine = "Korean"),
      order("Basil", 9.0)
    )

    val results = GroupMeanAnalysis.run(orders)
    // Italian precedes Korean. The means are (4 + 9 + 9) / 3 and (5 + 10) / 2.
    // Each item in results is tuple (cuisineName, meanCost)
    assertEquals(results.map(_._1), Vector("Italian", "Korean")) // Check cuisine name and order
    assertEqualsDouble(results(0)._2, 22.0 / 3, 1e-12) // Italian
    assertEqualsDouble(results(1)._2, 7.5, 1e-12) // Korean
    // 1e-12 allowed difference between the two numbers
  }

  // ai-assisted: #7 (E)
  // Q3: Checks rounding up, the all-restaurant threshold and filtering.
  // order(restaurant, cost, delivery)
  test("Q3 rounds the cutoff up and uses the unweighted threshold across all restaurants") {
    val orders = Vector(
      order("Juniper", 48.0, 12.0),
      order("Cobalt", 42.0, 30.0),
      order("Orchard", 36.0, 24.0),
      order("Aster", 34.001, 20.0),
      order("Basil", 34.004, 21.0),
      order("Elm", 10.25, 15.0)
    ) ++ Vector.fill(5)(order("Dahlia", 5.0, 70.0))

    // ceil(0.30 × 7) = 3 (top 3: Juniper, Cobalt, Orchard).
    // Unweighted threshold across all 7 restaurants: (12 + 30 + 24 + 20 + 21 + 15 + 70) / 7 = 192 / 7 ≈ 27.43.
    // A weighted mean (Dahlia × 5) would be 472 / 11 ≈ 42.91 and wrongly keep Cobalt.
    // Juniper (12.0) and Orchard (24.0) are below 27.43, Cobalt (30.0) is above it, and Aster falls outside the top three.
    assertEquals(
      TopPercentConditionAnalysis.run(orders),
      Vector(EntityMetrics("Juniper", 48.0, 12.0), EntityMetrics("Orchard", 36.0, 24.0))
    )
  }

  // ai-assisted: #7 (E)
  test("Q3 excludes delivery time equal to the threshold without filling the vacant place") {
    val orders = List(
      order("First", 30.0, 20.0), order("Second", 20.0, 10.0), order("Third", 10.0, 30.0)
    )

    // ceil(0.30 × 3) = 1 and First's delivery time equals (20 + 10 + 30) / 3 = 20.
    assertEquals(TopPercentConditionAnalysis.run(orders), Vector.empty[EntityMetrics])
  }

  // Checks average cost and the rounded-cost name tie-break
  test("Q3 uses mean cost and breaks a rounded tie at the cutoff by name") {
    val orders = Vector(
      order("Juniper", 40.0, 10.0),
      order("Basil", 30.004, 11.0),
      order("Aster", 20.0, 8.0),
      order("Aster", 40.0, 12.0),
      order("Fern", 5.0, 49.0)
    )

    // ceil(0.30 × 4) = 2. Aster's mean cost is (20 + 40) / 2 = 30, tied with Basil at 2 dp.
    // Juniper and Aster each have a mean delivery time of 10, below (10 + 11 + 10 + 49) / 4 = 20.
    assertEquals(
      TopPercentConditionAnalysis.run(orders),
      Vector(EntityMetrics("Juniper", 40.0, 10.0), EntityMetrics("Aster", 30.0, 10.0))
    )
  }

  test("Q3 keeps Alpha at the cutoff across all permutations of identical order costs") {
    val alphaCosts = Vector(8.85, 10.59, 11.62, 23.56)
    val bravo = Vector(8.85, 10.59, 23.56, 11.62).map(cost => order("Bravo", cost, 15.0))
    val charlie = Vector(order("Charlie", 5.0, 35.0))

    // ceil(0.30 × 3) = 1. Both Alpha and Bravo average (8.85 + 10.59 + 11.62 + 23.56) / 4 = 54.62 / 4 = 13.655 -> 13.66.
    // Threshold is (15 + 15 + 35) / 3 = 65 / 3 ≈ 21.67; Alpha's delivery (15.0) is below it and Alpha beats Bravo by name.
    for perm <- alphaCosts.permutations do
      val alpha = perm.map(cost => order("Alpha", cost, 15.0))
      assertEquals(
        TopPercentConditionAnalysis.run(bravo ++ charlie ++ alpha),
        Vector(EntityMetrics("Alpha", 13.655, 15.0))
      )
  }

  test("Q3 excludes identical fractional delivery averages equal to the threshold") {
    val deliveryTimes = Vector(21.0, 21.0, 22.0, 22.0, 22.0)
    val orders =
      deliveryTimes.map(d => order("Alpha", 30.0, d)) ++
        deliveryTimes.map(d => order("Bravo", 20.0, d)) ++
        deliveryTimes.map(d => order("Charlie", 10.0, d))

    // Every restaurant averages (21 + 21 + 22 + 22 + 22) / 5 = 108 / 5 = 21.6 minutes.
    // The unweighted threshold across all 3 restaurants is also 21.6, so no restaurant satisfies a2 < 21.6.
    assertEquals(TopPercentConditionAnalysis.run(orders), Vector.empty[EntityMetrics])
  }

  // Checks the percentage of distinct customers who ordered in more than one distinct day category
  test("Q4 counts distinct customers with multiple distinct day categories") {
    val orders = List(
      order("Fern", 12.0, customer = "1"),
      order("Aster", 8.0, customer = "1", day = "Weekend"),
      order("Fern", 15.0, customer = "2"),
      order("Basil", 2.0, customer = "2"),
      order("Aster", 3.5, customer = "3", day = "Weekend")
    )

    // Only customer 1 spans two categories. The three distinct customers give 1 / 3 × 100.
    assertEquals(
      RepeatRateAnalysis.execute(orders),
      ReportSection("Q4", Vector(Vector(Text("repeat_rate"), Decimal(100.0 / 3))))
    )
  }

  test("Main runs Q1 through Q4 in report order on the same accepted orders") {
    val orders = Vector(
      order("Fern", 10.0, 10.0, customer = "1"),
      order("Fern", 20.0, 10.0, customer = "1", day = "Weekend"),
      order("Basil", 5.0, 30.0, cuisine = "Korean", customer = "2")
    )

    // Q1 totals are 10 + 20 = 30 and 5. Q2 means are 30 / 2 = 15 and 5 / 1 = 5.
    // Q3 keeps the top ceil(0.30 × 2) = 1 restaurant. Fern's delivery time (10) is below (10 + 30) / 2 = 20.
    // Q4 counts one customer in both periods out of two customers, giving 50%.
    assertEquals(
      Main.sectionsFor(orders),
      List(
        ReportSection("Q1", Vector(
          Vector(Count(1), Text("Fern"), Decimal(30.0)),
          Vector(Count(2), Text("Basil"), Decimal(5.0))
        )),
        ReportSection("Q2", Vector(
          Vector(Text("Italian"), Decimal(15.0)),
          Vector(Text("Korean"), Decimal(5.0))
        )),
        ReportSection("Q3", Vector(Vector(Text("Fern"), Decimal(15.0), Decimal(10.0)))),
        ReportSection("Q4", Vector(Vector(Text("repeat_rate"), Decimal(50.0))))
      )
    )
  }

  // Checks empty input
  test("all four analyses execute polymorphically on empty input") {
    // No orders means no groups or ranked rows. Q4 emits its defined zero-customer percentage.
    assertEquals(
      Main.sectionsFor(Nil),
      List(
        ReportSection("Q1", Vector.empty),
        ReportSection("Q2", Vector.empty),
        ReportSection("Q3", Vector.empty),
        ReportSection("Q4", Vector(Vector(Text("repeat_rate"), Decimal(0.0))))
      )
    )
  }