# D1 — Composable Query API
## Design Decisions
The `Query[-A, +B]` trait shows a reusable transformation from `Seq[A]` to `Seq[B]`.

The `map`, `filter` and `andThen` methods return new queries. This can allow operations to be 
composed and executed through `run`. The companion object `Query` also provide query factories 
that be able to reuse `Stats` helpers, avoiding duplication and separating statistical operations from 
dataset-specific logic.

Q1 combines grouping, summation and top-N selection. Q2 combines grouping, averaging 
and sorting. Q3 additionally uses `attachContext` to preserve the overall restaurant-level 
delivery-time mean before selecting and filtering the top 30%.

## Design Trade-off
The `attachContext` method computes the shared delivery-time threshold once and keep it throughout 
subsequent operations. However, pairing every restaurant with the threshold brings additional 
collection transformation and tuple allocations. It is also trading memory efficiency for correctness, 
readability and composability. 

## Variance Justification
Contravariance `(-A)` allows `Query[ParseError, Int]` to substitute for `Query[MissingField, Int]`.
Since `MissingField` is a subtype of `ParseError`, with `-A`, a query accepting all parse errors can 
safely go with missing-field errors too.

Covariance `(+B)` allows `Query[MissingField, MissingField]` to substitute for `Query[MissingField, ParseError]` 
because every `MissingField` is a `ParseError`. A query producing `MissingField` can be treated as producing 
`ParseError` too.

Without `-A` and `+B`, the corresponding type parameters would become invariant, then 
both substitution examples in `QuerySuite.scala` would fail compilation.

## Execution
The marker can execute the composed analyses using:
`sbt "run data/dataset.csv"`
