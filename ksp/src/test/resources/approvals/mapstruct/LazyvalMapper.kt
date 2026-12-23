package test

import jakarta.`annotation`.Generated
import java.time.LocalDate
import kotlin.Int
import kotlin.String
import kotlin.jvm.JvmStatic
import scenarios.kotlin.Ids
import scenarios.kotlin.Isbn
import scenarios.kotlin.NullableQuantity
import scenarios.kotlin.OrderDate
import scenarios.kotlin.Quantity

@Generated("com.qualityminds.lazyval.ksp.internal.codegen.MapstructGenerator")
public interface LazyvalMapper {
  public companion object {
    @JvmStatic
    public fun mapIdsProductIdToString(type: Ids.ProductId?): String? = type?.value

    @JvmStatic
    public fun mapStringToIdsProductId(`value`: String?): Ids.ProductId? = value?.let { Ids.ProductId.of(it) }

    @JvmStatic
    public fun mapIsbnToString(type: Isbn?): String? = type?.value

    @JvmStatic
    public fun mapStringToIsbn(`value`: String?): Isbn? = value?.let { Isbn.parse(it) }

    @JvmStatic
    public fun mapNullableQuantityToInt(type: NullableQuantity): Int = type.value

    @JvmStatic
    public fun mapIntToNullableQuantity(`value`: Int): NullableQuantity? = NullableQuantity.ofNullable(value)

    @JvmStatic
    public fun mapOrderDateToLocalDate(type: OrderDate?): LocalDate? = type?.date

    @JvmStatic
    public fun mapLocalDateToOrderDate(`value`: LocalDate?): OrderDate? = value?.let { OrderDate(it) }

    @JvmStatic
    public fun mapQuantityToInt(type: Quantity): Int = type.value

    @JvmStatic
    public fun mapIntToQuantity(`value`: Int): Quantity = Quantity.of(value)
  }
}
