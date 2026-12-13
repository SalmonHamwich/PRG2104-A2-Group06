package a2

import a2.analysis.{Query, Stats}
import a2.model.ParseError
import a2.model.ParseError.MissingField

class QuerySuite extends munit.FunSuite:
  test("grouping, sorting, mapping, and filtering compose in sequence") {
    val query = Query.groupAggregate((value: String) => value.length)(_.size)
      .andThen(Query.sortBy[(Int, Int), Int](_._1))
      .filter { case (_, count) => count > 1 }
      .map { case (length, count) => s"$length:$count" }

    // Length 1 has a and b, length 2 has cc and ee, and length 3 has only ddd.
    assertEquals(query.run(List("cc", "a", "ddd", "b", "ee")), Seq("1:2", "2:2"))

    /**
     * 1.Group by length
     * Length 1 contains "a" and "b". Length 2 contains "cc" and "ee". Length 3 contains "ddd".
     * 2.Count each group
     * The pairs are (1, 2), (2, 2) and (3, 1).
     * 3.Sort by length
     * They are ordered from length 1 to length 3.
     * 4.Keep counts greater than 1
     * (3, 1) is removed.
     * 5.Convert the remaining pairs to strings
     * The output contains "1:2" and "2:2". */
  }

// A value calculated from the full input stays attached when the query selects only the top percentage of items
  test("context computed from the full input survives a top-percentage stage") {
    val query = Query.attachContext[Int, Double](items => Stats.meanBy(items)(identity))
      .andThen(Query.topPercent[(Int, Double), Int](30.0)(pair => -pair._1))

    // The full mean is (1 + 4 + 9 + 2) / 4 = 4, and ceil(0.30 × 4) = 2.
    assertEquals(query.run(Vector(1, 4, 9, 2)), Seq((9, 4.0), (4, 4.0)))
  }

  // ai-assisted: #8 (E)
  test("a query accepting any parse error can accept only missing-field errors") {
    val recordNumbers: Query[ParseError, Int] = errors => errors.map(_.recordNumber)
    val missingFieldNumbers: Query[MissingField, Int] = recordNumbers

    // The query projects the record number, which is 7 in the supplied error.
    assertEquals(missingFieldNumbers.run(List(MissingField(7, "customer_id"))), Seq(7))
  }
  // ai-assisted: #8 (E)
  test("a query returning missing-field errors can return parse errors by covariance") {
    val fieldErrors: Query[MissingField, MissingField] = errors => errors
    val parseErrors: Query[MissingField, ParseError] = fieldErrors
    val error = MissingField(2, "delivery_time")

    // The identity transformation returns the supplied error as the sole output.
    assertEquals(parseErrors.run(List(error)), Seq[ParseError](error))
  }

  test("generic means accept integer metrics beyond an Int-sized total") {
    // (Int.MaxValue + Int.MaxValue) / 2 is still Int.MaxValue.
    assertEquals(Stats.meanBy(List(Int.MaxValue, Int.MaxValue))(identity), Int.MaxValue.toDouble)
  }
