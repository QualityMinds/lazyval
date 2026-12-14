package test;

import java.time.LocalDate;
import javax.annotation.processing.Generated;
import scenarios.java.Ids;
import scenarios.java.Isbn;
import scenarios.java.OrderDate;
import scenarios.java.Quantity;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.core.Version;
import tools.jackson.databind.BeanProperty;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JacksonModule;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.deser.std.StdDeserializer;
import tools.jackson.databind.module.SimpleDeserializers;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.module.SimpleSerializers;
import tools.jackson.databind.ser.std.StdSerializer;

/**
 * Jackson module with a serializer and a deserializer per domain-primitive.
 * <p>
 * The ones of a single domain-primitive are also available on their own, e.g. {@code idsProductIdSerializer()} and
 * {@code idsProductIdDeserializer()}, to be registered with a module of your own.
 */
@Generated("com.qualityminds.lazyval.processor.internal.codegen.jackson.Jackson3Generator")
public class LazyvalJacksonModule extends SimpleModule {
  private static final ValueSerializer<Ids.ProductId> IDS_PRODUCT_ID_SERIALIZER = new IdsProductIdSerializer(null);

  private static final ValueSerializer<Isbn> ISBN_SERIALIZER = new IsbnSerializer(null);

  private static final ValueSerializer<OrderDate> ORDER_DATE_SERIALIZER = new OrderDateSerializer(null);

  private static final ValueSerializer<Quantity> QUANTITY_SERIALIZER = new QuantitySerializer();

  private static final ValueDeserializer<Ids.ProductId> IDS_PRODUCT_ID_DESERIALIZER = new IdsProductIdDeserializer(null);

  private static final ValueDeserializer<Isbn> ISBN_DESERIALIZER = new IsbnDeserializer(null);

  private static final ValueDeserializer<OrderDate> ORDER_DATE_DESERIALIZER = new OrderDateDeserializer(null);

  private static final ValueDeserializer<Quantity> QUANTITY_DESERIALIZER = new QuantityDeserializer(null);

  public LazyvalJacksonModule() {
    super("LazyvalJacksonModule", Version.unknownVersion());
  }

  @Override
  public void setupModule(JacksonModule.SetupContext context) {
    super.setupModule(context);
    SimpleSerializers sers = new SimpleSerializers();
    SimpleDeserializers desers = new SimpleDeserializers();
    sers.addSerializer(Ids.ProductId.class, idsProductIdSerializer());
    sers.addSerializer(Isbn.class, isbnSerializer());
    sers.addSerializer(OrderDate.class, orderDateSerializer());
    sers.addSerializer(Quantity.class, quantitySerializer());
    desers.addDeserializer(Ids.ProductId.class, idsProductIdDeserializer());
    desers.addDeserializer(Isbn.class, isbnDeserializer());
    desers.addDeserializer(OrderDate.class, orderDateDeserializer());
    desers.addDeserializer(Quantity.class, quantityDeserializer());
    context.addSerializers(sers);
    context.addDeserializers(desers);
  }

  public static ValueSerializer<Ids.ProductId> idsProductIdSerializer() {
    return IDS_PRODUCT_ID_SERIALIZER;
  }

  public static ValueSerializer<Isbn> isbnSerializer() {
    return ISBN_SERIALIZER;
  }

  public static ValueSerializer<OrderDate> orderDateSerializer() {
    return ORDER_DATE_SERIALIZER;
  }

  public static ValueSerializer<Quantity> quantitySerializer() {
    return QUANTITY_SERIALIZER;
  }

  public static ValueDeserializer<Ids.ProductId> idsProductIdDeserializer() {
    return IDS_PRODUCT_ID_DESERIALIZER;
  }

  public static ValueDeserializer<Isbn> isbnDeserializer() {
    return ISBN_DESERIALIZER;
  }

  public static ValueDeserializer<OrderDate> orderDateDeserializer() {
    return ORDER_DATE_DESERIALIZER;
  }

  public static ValueDeserializer<Quantity> quantityDeserializer() {
    return QUANTITY_DESERIALIZER;
  }

  private static final class IdsProductIdSerializer extends StdSerializer<Ids.ProductId> {
    private final ValueSerializer<Object> innerSerializer;

    protected IdsProductIdSerializer(ValueSerializer<Object> innerSerializer) {
      super(Ids.ProductId.class);
      this.innerSerializer = innerSerializer;
    }

    @Override
    public ValueSerializer<?> createContextual(SerializationContext provider,
        BeanProperty property) {
      return new IdsProductIdSerializer(provider.findContentValueSerializer(String.class, property));
    }

    @Override
    public void serialize(Ids.ProductId value, JsonGenerator gen, SerializationContext provider) {
      innerSerializer.serialize(value.value(), gen, provider);
    }
  }

  private static final class IsbnSerializer extends StdSerializer<Isbn> {
    private final ValueSerializer<Object> innerSerializer;

    protected IsbnSerializer(ValueSerializer<Object> innerSerializer) {
      super(Isbn.class);
      this.innerSerializer = innerSerializer;
    }

    @Override
    public ValueSerializer<?> createContextual(SerializationContext provider,
        BeanProperty property) {
      return new IsbnSerializer(provider.findContentValueSerializer(String.class, property));
    }

    @Override
    public void serialize(Isbn value, JsonGenerator gen, SerializationContext provider) {
      innerSerializer.serialize(value.getValue(), gen, provider);
    }
  }

  private static final class OrderDateSerializer extends StdSerializer<OrderDate> {
    private final ValueSerializer<Object> innerSerializer;

    protected OrderDateSerializer(ValueSerializer<Object> innerSerializer) {
      super(OrderDate.class);
      this.innerSerializer = innerSerializer;
    }

    @Override
    public ValueSerializer<?> createContextual(SerializationContext provider,
        BeanProperty property) {
      return new OrderDateSerializer(provider.findContentValueSerializer(LocalDate.class, property));
    }

    @Override
    public void serialize(OrderDate value, JsonGenerator gen, SerializationContext provider) {
      innerSerializer.serialize(value.value(), gen, provider);
    }
  }

  private static final class QuantitySerializer extends StdSerializer<Quantity> {
    protected QuantitySerializer() {
      super(Quantity.class);
    }

    @Override
    public void serialize(Quantity value, JsonGenerator gen, SerializationContext provider) {
      gen.writeNumber(value.value());
    }
  }

  private static final class IdsProductIdDeserializer extends StdDeserializer<Ids.ProductId> {
    private final ValueDeserializer<Object> innerDeserializer;

    protected IdsProductIdDeserializer(ValueDeserializer<Object> innerDeserializer) {
      super(Ids.ProductId.class);
      this.innerDeserializer = innerDeserializer;
    }

    @Override
    public ValueDeserializer<?> createContextual(DeserializationContext ctxt,
        BeanProperty property) {
      return new IdsProductIdDeserializer(ctxt.findContextualValueDeserializer(ctxt.constructType(String.class), property));
    }

    @Override
    public Ids.ProductId deserialize(JsonParser p, DeserializationContext ctxt) {
      String value = (String) innerDeserializer.deserialize(p, ctxt);
      if (value == null) {
        return null;
      }
      return Ids.ProductId.of(value);
    }
  }

  private static final class IsbnDeserializer extends StdDeserializer<Isbn> {
    private final ValueDeserializer<Object> innerDeserializer;

    protected IsbnDeserializer(ValueDeserializer<Object> innerDeserializer) {
      super(Isbn.class);
      this.innerDeserializer = innerDeserializer;
    }

    @Override
    public ValueDeserializer<?> createContextual(DeserializationContext ctxt,
        BeanProperty property) {
      return new IsbnDeserializer(ctxt.findContextualValueDeserializer(ctxt.constructType(String.class), property));
    }

    @Override
    public Isbn deserialize(JsonParser p, DeserializationContext ctxt) {
      String value = (String) innerDeserializer.deserialize(p, ctxt);
      if (value == null) {
        return null;
      }
      return Isbn.parse(value);
    }
  }

  private static final class OrderDateDeserializer extends StdDeserializer<OrderDate> {
    private final ValueDeserializer<Object> innerDeserializer;

    protected OrderDateDeserializer(ValueDeserializer<Object> innerDeserializer) {
      super(OrderDate.class);
      this.innerDeserializer = innerDeserializer;
    }

    @Override
    public ValueDeserializer<?> createContextual(DeserializationContext ctxt,
        BeanProperty property) {
      return new OrderDateDeserializer(ctxt.findContextualValueDeserializer(ctxt.constructType(LocalDate.class), property));
    }

    @Override
    public OrderDate deserialize(JsonParser p, DeserializationContext ctxt) {
      LocalDate value = (LocalDate) innerDeserializer.deserialize(p, ctxt);
      if (value == null) {
        return null;
      }
      return new OrderDate(value);
    }
  }

  private static final class QuantityDeserializer extends StdDeserializer<Quantity> {
    private final ValueDeserializer<Object> innerDeserializer;

    protected QuantityDeserializer(ValueDeserializer<Object> innerDeserializer) {
      super(Quantity.class);
      this.innerDeserializer = innerDeserializer;
    }

    @Override
    public ValueDeserializer<?> createContextual(DeserializationContext ctxt,
        BeanProperty property) {
      return new QuantityDeserializer(ctxt.findContextualValueDeserializer(ctxt.constructType(int.class), property));
    }

    @Override
    public Quantity deserialize(JsonParser p, DeserializationContext ctxt) {
      int value;
      if (p.isExpectedNumberIntToken()) {
        value = p.getIntValue();
      } else {
        value = (Integer) innerDeserializer.deserialize(p, ctxt);
      }
      return Quantity.of(value);
    }
  }
}
