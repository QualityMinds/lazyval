package test

import io.quarkus.jackson.JsonMapperBuilderCustomizer
import jakarta.inject.Singleton
import java.time.LocalDate
import kotlin.Any
import kotlin.Int
import kotlin.String
import scenarios.kotlin.Ids
import scenarios.kotlin.Isbn
import scenarios.kotlin.NullableQuantity
import scenarios.kotlin.OrderDate
import scenarios.kotlin.Quantity
import tools.jackson.core.JsonGenerator
import tools.jackson.core.JsonParser
import tools.jackson.core.Version
import tools.jackson.databind.BeanProperty
import tools.jackson.databind.DeserializationContext
import tools.jackson.databind.JacksonModule
import tools.jackson.databind.SerializationContext
import tools.jackson.databind.ValueDeserializer
import tools.jackson.databind.ValueSerializer
import tools.jackson.databind.deser.std.StdDeserializer
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.module.SimpleDeserializers
import tools.jackson.databind.module.SimpleModule
import tools.jackson.databind.module.SimpleSerializers
import tools.jackson.databind.ser.std.StdSerializer

@Singleton
public class LazyvalJacksonModule : SimpleModule("LazyvalJacksonModule", Version.unknownVersion()),
    JsonMapperBuilderCustomizer {
  override fun setupModule(context: JacksonModule.SetupContext) {
    super.setupModule(context)
    val sers = SimpleSerializers()
    val desers = SimpleDeserializers()
    sers.addSerializer(Ids.ProductId::class.java, idsProductIdSerializer)
    sers.addSerializer(Isbn::class.java, isbnSerializer)
    sers.addSerializer(NullableQuantity::class.java, nullableQuantitySerializer)
    sers.addSerializer(OrderDate::class.java, orderDateSerializer)
    sers.addSerializer(Quantity::class.java, quantitySerializer)
    desers.addDeserializer(Ids.ProductId::class.java, idsProductIdDeserializer)
    desers.addDeserializer(Isbn::class.java, isbnDeserializer)
    desers.addDeserializer(NullableQuantity::class.java, nullableQuantityDeserializer)
    desers.addDeserializer(OrderDate::class.java, orderDateDeserializer)
    desers.addDeserializer(Quantity::class.java, quantityDeserializer)
    context.addSerializers(sers)
    context.addDeserializers(desers)
  }

  override fun customize(builder: JsonMapper.Builder) {
    builder.addModule(this)
  }

  public companion object {
    private val idsProductIdSerializer: IdsProductIdSerializer = IdsProductIdSerializer()

    private val isbnSerializer: IsbnSerializer = IsbnSerializer()

    private val nullableQuantitySerializer: NullableQuantitySerializer =
        NullableQuantitySerializer()

    private val orderDateSerializer: OrderDateSerializer = OrderDateSerializer()

    private val quantitySerializer: QuantitySerializer = QuantitySerializer()

    private val idsProductIdDeserializer: IdsProductIdDeserializer = IdsProductIdDeserializer()

    private val isbnDeserializer: IsbnDeserializer = IsbnDeserializer()

    private val nullableQuantityDeserializer: NullableQuantityDeserializer =
        NullableQuantityDeserializer()

    private val orderDateDeserializer: OrderDateDeserializer = OrderDateDeserializer()

    private val quantityDeserializer: QuantityDeserializer = QuantityDeserializer()
  }

  private class IdsProductIdSerializer(
    private val innerSerializer: ValueSerializer<Any>? = null,
  ) : StdSerializer<Ids.ProductId>(Ids.ProductId::class.java) {
    override fun createContextual(ctx: SerializationContext, `property`: BeanProperty?): ValueSerializer<*> = IdsProductIdSerializer(ctx.findContentValueSerializer(String::class.java, property))

    override fun serialize(
      `value`: Ids.ProductId,
      gen: JsonGenerator,
      ctx: SerializationContext,
    ) {
      checkNotNull(innerSerializer).serialize(value.value, gen, ctx)
    }
  }

  private class IsbnSerializer(
    private val innerSerializer: ValueSerializer<Any>? = null,
  ) : StdSerializer<Isbn>(Isbn::class.java) {
    override fun createContextual(ctx: SerializationContext, `property`: BeanProperty?): ValueSerializer<*> = IsbnSerializer(ctx.findContentValueSerializer(String::class.java, property))

    override fun serialize(
      `value`: Isbn,
      gen: JsonGenerator,
      ctx: SerializationContext,
    ) {
      checkNotNull(innerSerializer).serialize(value.value, gen, ctx)
    }
  }

  private class NullableQuantitySerializer : StdSerializer<NullableQuantity>(NullableQuantity::class.java) {
    override fun serialize(
      `value`: NullableQuantity,
      gen: JsonGenerator,
      ctx: SerializationContext,
    ) {
      gen.writeNumber(value.value)
    }
  }

  private class OrderDateSerializer(
    private val innerSerializer: ValueSerializer<Any>? = null,
  ) : StdSerializer<OrderDate>(OrderDate::class.java) {
    override fun createContextual(ctx: SerializationContext, `property`: BeanProperty?): ValueSerializer<*> = OrderDateSerializer(ctx.findContentValueSerializer(LocalDate::class.java, property))

    override fun serialize(
      `value`: OrderDate,
      gen: JsonGenerator,
      ctx: SerializationContext,
    ) {
      checkNotNull(innerSerializer).serialize(value.date, gen, ctx)
    }
  }

  private class QuantitySerializer : StdSerializer<Quantity>(Quantity::class.java) {
    override fun serialize(
      `value`: Quantity,
      gen: JsonGenerator,
      ctx: SerializationContext,
    ) {
      gen.writeNumber(value.value)
    }
  }

  private class IdsProductIdDeserializer(
    private val innerDeserializer: ValueDeserializer<Any>? = null,
  ) : StdDeserializer<Ids.ProductId?>(Ids.ProductId::class.java) {
    override fun createContextual(ctx: DeserializationContext, `property`: BeanProperty?): ValueDeserializer<*> = IdsProductIdDeserializer(ctx.findContextualValueDeserializer(ctx.constructType(String::class.java), property))

    override fun deserialize(p: JsonParser, ctx: DeserializationContext): Ids.ProductId? {
      val value = checkNotNull(innerDeserializer).deserialize(p, ctx) as String?
      return value?.let { Ids.ProductId.of(it) }
    }
  }

  private class IsbnDeserializer(
    private val innerDeserializer: ValueDeserializer<Any>? = null,
  ) : StdDeserializer<Isbn?>(Isbn::class.java) {
    override fun createContextual(ctx: DeserializationContext, `property`: BeanProperty?): ValueDeserializer<*> = IsbnDeserializer(ctx.findContextualValueDeserializer(ctx.constructType(String::class.java), property))

    override fun deserialize(p: JsonParser, ctx: DeserializationContext): Isbn? {
      val value = checkNotNull(innerDeserializer).deserialize(p, ctx) as String?
      return value?.let { Isbn.parse(it) }
    }
  }

  private class NullableQuantityDeserializer(
    private val innerDeserializer: ValueDeserializer<Any>? = null,
  ) : StdDeserializer<NullableQuantity?>(NullableQuantity::class.java) {
    override fun createContextual(ctx: DeserializationContext, `property`: BeanProperty?): ValueDeserializer<*> = NullableQuantityDeserializer(ctx.findContextualValueDeserializer(ctx.constructType(Int::class.java), property))

    override fun deserialize(p: JsonParser, ctx: DeserializationContext): NullableQuantity? {
      val value = if (p.isExpectedNumberIntToken) {
        p.intValue
      } else {
        checkNotNull(innerDeserializer).deserialize(p, ctx) as Int
      }
      return NullableQuantity.ofNullable(value)
    }
  }

  private class OrderDateDeserializer(
    private val innerDeserializer: ValueDeserializer<Any>? = null,
  ) : StdDeserializer<OrderDate?>(OrderDate::class.java) {
    override fun createContextual(ctx: DeserializationContext, `property`: BeanProperty?): ValueDeserializer<*> = OrderDateDeserializer(ctx.findContextualValueDeserializer(ctx.constructType(LocalDate::class.java), property))

    override fun deserialize(p: JsonParser, ctx: DeserializationContext): OrderDate? {
      val value = checkNotNull(innerDeserializer).deserialize(p, ctx) as LocalDate?
      return value?.let { OrderDate(it) }
    }
  }

  private class QuantityDeserializer(
    private val innerDeserializer: ValueDeserializer<Any>? = null,
  ) : StdDeserializer<Quantity>(Quantity::class.java) {
    override fun createContextual(ctx: DeserializationContext, `property`: BeanProperty?): ValueDeserializer<*> = QuantityDeserializer(ctx.findContextualValueDeserializer(ctx.constructType(Int::class.java), property))

    override fun deserialize(p: JsonParser, ctx: DeserializationContext): Quantity {
      val value = if (p.isExpectedNumberIntToken) {
        p.intValue
      } else {
        checkNotNull(innerDeserializer).deserialize(p, ctx) as Int
      }
      return Quantity.of(value)
    }
  }
}
