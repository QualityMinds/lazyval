package test.boundary.persistence.cassandra;

import com.datastax.oss.driver.api.core.type.codec.MappingCodec;
import com.datastax.oss.driver.api.core.type.codec.TypeCodec;
import com.datastax.oss.driver.api.core.type.codec.TypeCodecs;
import com.datastax.oss.driver.api.core.type.reflect.GenericType;
import scenarios.java.Ids;
import scenarios.java.Isbn;
import scenarios.java.OrderDate;
import scenarios.java.Quantity;

import javax.annotation.processing.Generated;
import java.time.LocalDate;

/**
 * DataStax {@link TypeCodec}s for the domain-primitives: all of them via {@link #all()}, or the one
 * of a single domain-primitive, e.g. {@code idsProductIdCodec()}.
 */
@Generated("com.qualityminds.lazyval.processor.internal.codegen.cassandra.CassandraCodecGenerator")
public final class LazyvalCassandraCodecs {
  private static final TypeCodec<Ids.ProductId> IDS_PRODUCT_ID_CODEC = new IdsProductIdCodec();

  private static final TypeCodec<Isbn> ISBN_CODEC = new IsbnCodec();

  private static final TypeCodec<OrderDate> ORDER_DATE_CODEC = new OrderDateCodec();

  private static final TypeCodec<Quantity> QUANTITY_CODEC = new QuantityCodec();

  private LazyvalCassandraCodecs() {
  }

  /**
   * Returns an array of all generated {@link TypeCodec}s for lazyval wrapper types.
   * <p>
   * Use this method to register all codecs at once, e.g.:
   * <pre>{@code
   * CqlSession session = CqlSession.builder()
   *     .addTypeCodecs(LazyvalCassandraCodecs.all())
   *     .build();
   * }</pre>
   * <p>
   * User-supplied codecs configured via {@code lazyval.cassandra.codecs} are
   * appended to the array so they take precedence in DataStax's last-registered-wins
   * resolution.
   *
   * @return an array containing one codec instance per generated wrapper type,
   * followed by one instance of each user-supplied codec
   */
  public static TypeCodec<?>[] all() {
    return new TypeCodec[] {
            idsProductIdCodec(),
            isbnCodec(),
            orderDateCodec(),
            quantityCodec()
        };
  }

  public static TypeCodec<Ids.ProductId> idsProductIdCodec() {
    return IDS_PRODUCT_ID_CODEC;
  }

  public static TypeCodec<Isbn> isbnCodec() {
    return ISBN_CODEC;
  }

  public static TypeCodec<OrderDate> orderDateCodec() {
    return ORDER_DATE_CODEC;
  }

  public static TypeCodec<Quantity> quantityCodec() {
    return QUANTITY_CODEC;
  }

  private static final class IdsProductIdCodec extends MappingCodec<String, Ids.ProductId> {
    public IdsProductIdCodec() {
      super(TypeCodecs.TEXT, GenericType.of(Ids.ProductId.class));
    }

    @Override
    protected Ids.ProductId innerToOuter(String value) {
      if (value == null) {
        return null;
      }
      return Ids.ProductId.of(value);
    }

    @Override
    protected String outerToInner(Ids.ProductId value) {
      if (value == null) {
        return null;
      }
      return value.value();
    }
  }

  private static final class IsbnCodec extends MappingCodec<String, Isbn> {
    public IsbnCodec() {
      super(TypeCodecs.TEXT, GenericType.of(Isbn.class));
    }

    @Override
    protected Isbn innerToOuter(String value) {
      if (value == null) {
        return null;
      }
      return Isbn.parse(value);
    }

    @Override
    protected String outerToInner(Isbn value) {
      if (value == null) {
        return null;
      }
      return value.getValue();
    }
  }

  private static final class OrderDateCodec extends MappingCodec<LocalDate, OrderDate> {
    public OrderDateCodec() {
      super(TypeCodecs.DATE, GenericType.of(OrderDate.class));
    }

    @Override
    protected OrderDate innerToOuter(LocalDate value) {
      if (value == null) {
        return null;
      }
      return new OrderDate(value);
    }

    @Override
    protected LocalDate outerToInner(OrderDate value) {
      if (value == null) {
        return null;
      }
      return value.value();
    }
  }

  private static final class QuantityCodec extends MappingCodec<Integer, Quantity> {
    public QuantityCodec() {
      super(TypeCodecs.INT, GenericType.of(Quantity.class));
    }

    @Override
    protected Quantity innerToOuter(Integer value) {
      if (value == null) {
        return null;
      }
      return Quantity.of((int) value);
    }

    @Override
    protected Integer outerToInner(Quantity value) {
      if (value == null) {
        return null;
      }
      return value.value();
    }
  }
}
