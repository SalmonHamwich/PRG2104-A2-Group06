package a2

import a2.analysis.{Query, Stats}
import a2.model.{ParseError, Rounding}
import a2.model.ParseError.MissingField

class QuerySuite extends munit.FunSuite:
  test("grouping, sorting, mapping, and filtering compose in sequence") {
    val query = Query.groupAggregate((value: String) => value.length)(_.size)
      .andThen(Query.sortBy[(Int, Int), Int](_._1))
      .filter { case (_, count) => count > 1 }
      .map { case (length, count) => s"$length:$count" }

    // Length 1 has a and b, length 2 has cc and ee, and length 3 has only ddd.
    assertEquals(query.run(List("cc", "a", "ddd", "b", "ee")), Seq("1:2", "2:2"))

    // 1. Group by length:
    //    Length 1 contains "a" and "b". Length 2 contains "cc" and "ee". Length 3 contains "ddd".
    // 2. Count each group:
    //    The pairs are (1, 2), (2, 2) and (3, 1).
    // 3. Sort by length:
    //    They are ordered from length 1 to length 3.
    // 4. Keep counts greater than 1:
    //    (3, 1) is removed.
    // 5. Convert the remaining pairs to strings:
    //    The output contains "1:2" and "2:2".
  }

  // A value calculated from the full input stays attached when the query selects only the top percentage of items.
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

  test("an invariant query rejects the same contravariant and covariant assignments") {
    trait PlainQuery[A, B]:
      def run(input: Seq[A]): Seq[B]

    val plainRecordNumbers: PlainQuery[ParseError, Int] = errors => errors.map(_.recordNumber)
    val plainFieldErrors: PlainQuery[MissingField, MissingField] = errors => errors
    val variantRecordNumbers: Query[ParseError, Int] = errors => errors.map(_.recordNumber)
    val variantFieldErrors: Query[MissingField, MissingField] = errors => errors

    // Empty input produces no elements (and exercises each val directly so -Wunused:all stays silent).
    assertEquals(plainRecordNumbers.run(Nil), Seq.empty)
    assertEquals(plainFieldErrors.run(Nil), Seq.empty)
    assertEquals(variantRecordNumbers.run(Nil), Seq.empty)
    assertEquals(variantFieldErrors.run(Nil), Seq.empty)

    // Positive controls: the same type ascriptions compile with zero errors on Query[-A, +B].
    assertEquals(compileErrors("(variantRecordNumbers: Query[MissingField, Int])"), "")
    assertEquals(compileErrors("(variantFieldErrors: Query[MissingField, ParseError])"), "")

    // Without -A, PlainQuery[ParseError, Int] fails with a type mismatch (Required: PlainQuery[MissingField, Int]).
    val contravariantError = compileErrors("(plainRecordNumbers: PlainQuery[MissingField, Int])")
    assert(contravariantError.contains("Required:"), contravariantError)

    // Without +B, PlainQuery[MissingField, MissingField] fails with a type mismatch (Required: PlainQuery[MissingField, ParseError]).
    val covariantError = compileErrors("(plainFieldErrors: PlainQuery[MissingField, ParseError])")
    assert(covariantError.contains("Required:"), covariantError)
  }

  test("generic means accept integer metrics beyond an Int-sized total") {
    // (Int.MaxValue + Int.MaxValue) / 2 is still Int.MaxValue.
    assertEquals(Stats.meanBy(List(Int.MaxValue, Int.MaxValue))(identity), Int.MaxValue.toDouble)
  }

  test("generic sums and means return zero for empty inputs") {
    // No items: sumBy starts from Int's zero, so 0. meanBy's empty check returns 0.0 instead of 0 / 0 = NaN.
    assertEquals(Stats.sumBy(List.empty[Int])(identity), 0)
    assertEquals(Stats.meanBy(List.empty[Double])(identity), 0.0)
  }

  test("generic means preserve exact decimal halfway values for HALF_UP rounding") {
    // Real-data regression (Balthazar Boulangerie): (15.52 + 21.25) / 2 = 36.77 / 2 = 18.385 -> 18.39 (HALF_UP).
    assertEquals(Rounding.round2dp(Stats.meanBy(List(15.52, 21.25))(identity)), BigDecimal("18.39"))
  }