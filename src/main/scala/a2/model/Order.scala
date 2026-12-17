package a2.model

// ai-assisted: #20 (B)
/** A validated food delivery order containing only the six columns named in `submission.json`.
  *
  * Columns not referenced by `submission.json` (`order_id`, `rating`, `food_preparation_time`)
  * are intentionally omitted so they are never validated and can never cause a row to be rejected.
  *
  * @param customerId     customer identifier (`customer_id`, text)
  * @param restaurantName restaurant name (`restaurant_name`, text)
  * @param cuisineType    cuisine category (`cuisine_type`, text)
  * @param dayOfWeek      ordering period (`day_of_the_week`, e.g. `"Weekday"` or `"Weekend"`)
  * @param costOfOrder    order cost (`cost_of_the_order`, finite numeric)
  * @param deliveryTime   delivery duration in minutes (`delivery_time`, finite numeric)
  */
final case class Order(
  customerId: String,
  restaurantName: String,
  cuisineType: String,
  dayOfWeek: String,
  costOfOrder: Double,
  deliveryTime: Double
)
