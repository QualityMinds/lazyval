package test;

import jakarta.json.bind.JsonbConfig;
import jakarta.json.bind.adapter.JsonbAdapter;
import scenarios.java.Ids;
import scenarios.java.Isbn;
import scenarios.java.OrderDate;
import scenarios.java.Quantity;

import javax.annotation.processing.Generated;
import java.time.LocalDate;

/**
 * JSON-B adapters for the domain-primitives: all of them via {@link #adapters()} or {@link #config()},
 * or the one of a single domain-primitive, e.g. {@code IDS_PRODUCT_ID_ADAPTER}.
 */
public class LazyvalJsonbAdapters {
  public static final JsonbAdapter<Ids.ProductId, String> IDS_PRODUCT_ID_ADAPTER = new IdsProductIdAdapter();

  public static final JsonbAdapter<Isbn, String> ISBN_ADAPTER = new IsbnAdapter();

  public static final JsonbAdapter<OrderDate, LocalDate> ORDER_DATE_ADAPTER = new OrderDateAdapter();

  public static final JsonbAdapter<Quantity, Integer> QUANTITY_ADAPTER = new QuantityAdapter();

  public static JsonbAdapter[] adapters() {
    return new JsonbAdapter[]{
            IDS_PRODUCT_ID_ADAPTER,
            ISBN_ADAPTER,
            ORDER_DATE_ADAPTER,
            QUANTITY_ADAPTER
        };
  }

  public static JsonbConfig config() {
    return new JsonbConfig().withAdapters(adapters());
  }

  @Generated("com.qualityminds.lazyval.processor.internal.codegen.JsonbGenerator")
  private static final class IdsProductIdAdapter implements JsonbAdapter<Ids.ProductId, String> {
    @Override
    public String adaptToJson(Ids.ProductId obj) throws Exception {
      return obj.value();
    }

    @Override
    public Ids.ProductId adaptFromJson(String value) throws Exception {
      return Ids.ProductId.of(value);
    }
  }

  @Generated("com.qualityminds.lazyval.processor.internal.codegen.JsonbGenerator")
  private static final class IsbnAdapter implements JsonbAdapter<Isbn, String> {
    @Override
    public String adaptToJson(Isbn obj) throws Exception {
      return obj.getValue();
    }

    @Override
    public Isbn adaptFromJson(String value) throws Exception {
      return Isbn.parse(value);
    }
  }

  @Generated("com.qualityminds.lazyval.processor.internal.codegen.JsonbGenerator")
  private static final class OrderDateAdapter implements JsonbAdapter<OrderDate, LocalDate> {
    @Override
    public LocalDate adaptToJson(OrderDate obj) throws Exception {
      return obj.value();
    }

    @Override
    public OrderDate adaptFromJson(LocalDate value) throws Exception {
      return new OrderDate(value);
    }
  }

  @Generated("com.qualityminds.lazyval.processor.internal.codegen.JsonbGenerator")
  private static final class QuantityAdapter implements JsonbAdapter<Quantity, Integer> {
    @Override
    public Integer adaptToJson(Quantity obj) throws Exception {
      return obj.value();
    }

    @Override
    public Quantity adaptFromJson(Integer value) throws Exception {
      return Quantity.of((int) value);
    }
  }
}
