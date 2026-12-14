package test

import jakarta.`annotation`.Generated
import jakarta.json.bind.JsonbConfig
import jakarta.json.bind.adapter.JsonbAdapter
import java.time.LocalDate
import kotlin.Array
import kotlin.Int
import kotlin.String
import kotlin.jvm.JvmStatic
import scenarios.kotlin.Ids
import scenarios.kotlin.Isbn
import scenarios.kotlin.NullableQuantity
import scenarios.kotlin.OrderDate
import scenarios.kotlin.Quantity

/**
 * JSON-B adapters for the domain-primitives: all of them via [adapters] or [config], or the one of
 * a single domain-primitive, e.g. `idsProductIdAdapter()`.
 */
public class LazyvalJsonbAdapters {
  public companion object {
    private val IDS_PRODUCT_ID_ADAPTER: JsonbAdapter<Ids.ProductId, String> = IdsProductIdAdapter()

    private val ISBN_ADAPTER: JsonbAdapter<Isbn, String> = IsbnAdapter()

    private val NULLABLE_QUANTITY_ADAPTER: JsonbAdapter<NullableQuantity, Int> =
        NullableQuantityAdapter()

    private val ORDER_DATE_ADAPTER: JsonbAdapter<OrderDate, LocalDate> = OrderDateAdapter()

    private val QUANTITY_ADAPTER: JsonbAdapter<Quantity, Int> = QuantityAdapter()

    @JvmStatic
    public fun adapters(): Array<JsonbAdapter<*, *>> = arrayOf(
      idsProductIdAdapter(),
      isbnAdapter(),
      nullableQuantityAdapter(),
      orderDateAdapter(),
      quantityAdapter()
    )

    @JvmStatic
    public fun config(): JsonbConfig = JsonbConfig().withAdapters(*adapters())

    @JvmStatic
    public fun idsProductIdAdapter(): JsonbAdapter<Ids.ProductId, String> = IDS_PRODUCT_ID_ADAPTER

    @JvmStatic
    public fun isbnAdapter(): JsonbAdapter<Isbn, String> = ISBN_ADAPTER

    @JvmStatic
    public fun nullableQuantityAdapter(): JsonbAdapter<NullableQuantity, Int> = NULLABLE_QUANTITY_ADAPTER

    @JvmStatic
    public fun orderDateAdapter(): JsonbAdapter<OrderDate, LocalDate> = ORDER_DATE_ADAPTER

    @JvmStatic
    public fun quantityAdapter(): JsonbAdapter<Quantity, Int> = QUANTITY_ADAPTER
  }

  @Generated("com.qualityminds.lazyval.ksp.internal.codegen.JsonbGenerator")
  private class IdsProductIdAdapter : JsonbAdapter<Ids.ProductId, String> {
    override fun adaptToJson(obj: Ids.ProductId): String = obj.value

    override fun adaptFromJson(`value`: String): Ids.ProductId? = Ids.ProductId.of(value)
  }

  @Generated("com.qualityminds.lazyval.ksp.internal.codegen.JsonbGenerator")
  private class IsbnAdapter : JsonbAdapter<Isbn, String> {
    override fun adaptToJson(obj: Isbn): String = obj.value

    override fun adaptFromJson(`value`: String): Isbn? = Isbn.parse(value)
  }

  @Generated("com.qualityminds.lazyval.ksp.internal.codegen.JsonbGenerator")
  private class NullableQuantityAdapter : JsonbAdapter<NullableQuantity, Int> {
    override fun adaptToJson(obj: NullableQuantity): Int = obj.value

    override fun adaptFromJson(`value`: Int): NullableQuantity? = NullableQuantity.ofNullable(value)
  }

  @Generated("com.qualityminds.lazyval.ksp.internal.codegen.JsonbGenerator")
  private class OrderDateAdapter : JsonbAdapter<OrderDate, LocalDate> {
    override fun adaptToJson(obj: OrderDate): LocalDate = obj.date

    override fun adaptFromJson(`value`: LocalDate): OrderDate? = OrderDate(value)
  }

  @Generated("com.qualityminds.lazyval.ksp.internal.codegen.JsonbGenerator")
  private class QuantityAdapter : JsonbAdapter<Quantity, Int> {
    override fun adaptToJson(obj: Quantity): Int = obj.value

    override fun adaptFromJson(`value`: Int): Quantity? = Quantity.of(value)
  }
}
