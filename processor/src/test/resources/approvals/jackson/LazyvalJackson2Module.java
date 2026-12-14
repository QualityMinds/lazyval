package test;

import com.fasterxml.jackson.core.JacksonException;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.Version;
import com.fasterxml.jackson.databind.BeanProperty;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.Module;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.deser.ContextualDeserializer;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.module.SimpleDeserializers;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.module.SimpleSerializers;
import com.fasterxml.jackson.databind.ser.ContextualSerializer;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import java.io.IOException;
import java.time.LocalDate;
import javax.annotation.processing.Generated;
import scenarios.java.Ids;
import scenarios.java.Isbn;
import scenarios.java.OrderDate;
import scenarios.java.Quantity;

/**
 * Jackson module with a serializer and a deserializer per domain-primitive.
 * <p>
 * The ones of a single domain-primitive are also available on their own, e.g. {@code idsProductIdSerializer()} and
 * {@code idsProductIdDeserializer()}, to be registered with a module of your own.
 */
@Generated("com.qualityminds.lazyval.processor.internal.codegen.jackson.Jackson2Generator")
public class LazyvalJackson2Module extends SimpleModule {
  private static final JsonSerializer<Ids.ProductId> IDS_PRODUCT_ID_SERIALIZER = new IdsProductIdSerializer(null);

  private static final JsonSerializer<Isbn> ISBN_SERIALIZER = new IsbnSerializer(null);

  private static final JsonSerializer<OrderDate> ORDER_DATE_SERIALIZER = new OrderDateSerializer(null);

  private static final JsonSerializer<Quantity> QUANTITY_SERIALIZER = new QuantitySerializer();

  private static final JsonDeserializer<Ids.ProductId> IDS_PRODUCT_ID_DESERIALIZER = new IdsProductIdDeserializer(null);

  private static final JsonDeserializer<Isbn> ISBN_DESERIALIZER = new IsbnDeserializer(null);

  private static final JsonDeserializer<OrderDate> ORDER_DATE_DESERIALIZER = new OrderDateDeserializer(null);

  private static final JsonDeserializer<Quantity> QUANTITY_DESERIALIZER = new QuantityDeserializer(null);

  public LazyvalJackson2Module() {
    super("LazyvalJackson2Module", Version.unknownVersion());
  }

  @Override
  public void setupModule(Module.SetupContext context) {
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

  public static JsonSerializer<Ids.ProductId> idsProductIdSerializer() {
    return IDS_PRODUCT_ID_SERIALIZER;
  }

  public static JsonSerializer<Isbn> isbnSerializer() {
    return ISBN_SERIALIZER;
  }

  public static JsonSerializer<OrderDate> orderDateSerializer() {
    return ORDER_DATE_SERIALIZER;
  }

  public static JsonSerializer<Quantity> quantitySerializer() {
    return QUANTITY_SERIALIZER;
  }

  public static JsonDeserializer<Ids.ProductId> idsProductIdDeserializer() {
    return IDS_PRODUCT_ID_DESERIALIZER;
  }

  public static JsonDeserializer<Isbn> isbnDeserializer() {
    return ISBN_DESERIALIZER;
  }

  public static JsonDeserializer<OrderDate> orderDateDeserializer() {
    return ORDER_DATE_DESERIALIZER;
  }

  public static JsonDeserializer<Quantity> quantityDeserializer() {
    return QUANTITY_DESERIALIZER;
  }

  private static final class IdsProductIdSerializer extends StdSerializer<Ids.ProductId> implements ContextualSerializer {
    private final JsonSerializer<Object> innerSerializer;

    protected IdsProductIdSerializer(JsonSerializer<Object> innerSerializer) {
      super(Ids.ProductId.class);
      this.innerSerializer = innerSerializer;
    }

    @Override
    public JsonSerializer<?> createContextual(SerializerProvider provider, BeanProperty property)
        throws JsonMappingException {
      return new IdsProductIdSerializer(provider.findContentValueSerializer(String.class, property));
    }

    @Override
    public void serialize(Ids.ProductId value, JsonGenerator gen, SerializerProvider provider)
        throws IOException {
      innerSerializer.serialize(value.value(), gen, provider);
    }
  }

  private static final class IsbnSerializer extends StdSerializer<Isbn> implements ContextualSerializer {
    private final JsonSerializer<Object> innerSerializer;

    protected IsbnSerializer(JsonSerializer<Object> innerSerializer) {
      super(Isbn.class);
      this.innerSerializer = innerSerializer;
    }

    @Override
    public JsonSerializer<?> createContextual(SerializerProvider provider, BeanProperty property)
        throws JsonMappingException {
      return new IsbnSerializer(provider.findContentValueSerializer(String.class, property));
    }

    @Override
    public void serialize(Isbn value, JsonGenerator gen, SerializerProvider provider) throws
        IOException {
      innerSerializer.serialize(value.getValue(), gen, provider);
    }
  }

  private static final class OrderDateSerializer extends StdSerializer<OrderDate> implements ContextualSerializer {
    private final JsonSerializer<Object> innerSerializer;

    protected OrderDateSerializer(JsonSerializer<Object> innerSerializer) {
      super(OrderDate.class);
      this.innerSerializer = innerSerializer;
    }

    @Override
    public JsonSerializer<?> createContextual(SerializerProvider provider, BeanProperty property)
        throws JsonMappingException {
      return new OrderDateSerializer(provider.findContentValueSerializer(LocalDate.class, property));
    }

    @Override
    public void serialize(OrderDate value, JsonGenerator gen, SerializerProvider provider) throws
        IOException {
      innerSerializer.serialize(value.value(), gen, provider);
    }
  }

  private static final class QuantitySerializer extends StdSerializer<Quantity> {
    protected QuantitySerializer() {
      super(Quantity.class);
    }

    @Override
    public void serialize(Quantity value, JsonGenerator gen, SerializerProvider provider) throws
        IOException {
      gen.writeNumber(value.value());
    }
  }

  private static final class IdsProductIdDeserializer extends StdDeserializer<Ids.ProductId> implements ContextualDeserializer {
    private final JsonDeserializer<Object> innerDeserializer;

    protected IdsProductIdDeserializer(JsonDeserializer<Object> innerDeserializer) {
      super(Ids.ProductId.class);
      this.innerDeserializer = innerDeserializer;
    }

    @Override
    public JsonDeserializer<?> createContextual(DeserializationContext ctxt, BeanProperty property)
        throws JsonMappingException {
      return new IdsProductIdDeserializer(ctxt.findContextualValueDeserializer(ctxt.constructType(String.class), property));
    }

    @Override
    public Ids.ProductId deserialize(JsonParser p, DeserializationContext ctxt) throws IOException,
        JacksonException {
      String value = (String) innerDeserializer.deserialize(p, ctxt);
      if (value == null) {
        return null;
      }
      return Ids.ProductId.of(value);
    }
  }

  private static final class IsbnDeserializer extends StdDeserializer<Isbn> implements ContextualDeserializer {
    private final JsonDeserializer<Object> innerDeserializer;

    protected IsbnDeserializer(JsonDeserializer<Object> innerDeserializer) {
      super(Isbn.class);
      this.innerDeserializer = innerDeserializer;
    }

    @Override
    public JsonDeserializer<?> createContextual(DeserializationContext ctxt, BeanProperty property)
        throws JsonMappingException {
      return new IsbnDeserializer(ctxt.findContextualValueDeserializer(ctxt.constructType(String.class), property));
    }

    @Override
    public Isbn deserialize(JsonParser p, DeserializationContext ctxt) throws IOException,
        JacksonException {
      String value = (String) innerDeserializer.deserialize(p, ctxt);
      if (value == null) {
        return null;
      }
      return Isbn.parse(value);
    }
  }

  private static final class OrderDateDeserializer extends StdDeserializer<OrderDate> implements ContextualDeserializer {
    private final JsonDeserializer<Object> innerDeserializer;

    protected OrderDateDeserializer(JsonDeserializer<Object> innerDeserializer) {
      super(OrderDate.class);
      this.innerDeserializer = innerDeserializer;
    }

    @Override
    public JsonDeserializer<?> createContextual(DeserializationContext ctxt, BeanProperty property)
        throws JsonMappingException {
      return new OrderDateDeserializer(ctxt.findContextualValueDeserializer(ctxt.constructType(LocalDate.class), property));
    }

    @Override
    public OrderDate deserialize(JsonParser p, DeserializationContext ctxt) throws IOException,
        JacksonException {
      LocalDate value = (LocalDate) innerDeserializer.deserialize(p, ctxt);
      if (value == null) {
        return null;
      }
      return new OrderDate(value);
    }
  }

  private static final class QuantityDeserializer extends StdDeserializer<Quantity> implements ContextualDeserializer {
    private final JsonDeserializer<Object> innerDeserializer;

    protected QuantityDeserializer(JsonDeserializer<Object> innerDeserializer) {
      super(Quantity.class);
      this.innerDeserializer = innerDeserializer;
    }

    @Override
    public JsonDeserializer<?> createContextual(DeserializationContext ctxt, BeanProperty property)
        throws JsonMappingException {
      return new QuantityDeserializer(ctxt.findContextualValueDeserializer(ctxt.constructType(int.class), property));
    }

    @Override
    public Quantity deserialize(JsonParser p, DeserializationContext ctxt) throws IOException,
        JacksonException {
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
