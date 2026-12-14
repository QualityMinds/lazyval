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
 * or the one of a single domain-primitive, e.g. {@code idsProductIdAdapter()}.
 */
public class LazyvalJsonbAdapters {
  private static final JsonbAdapter<Ids.ProductId, String> IDS_PRODUCT_ID_ADAPTER = new IdsProductIdAdapter();

  private static final JsonbAdapter<Isbn, String> ISBN_ADAPTER = new IsbnAdapter();

  private static final JsonbAdapter<OrderDate, LocalDate> ORDER_DATE_ADAPTER = new OrderDateAdapter();

  private static final JsonbAdapter<Quantity, Integer> QUANTITY_ADAPTER = new QuantityAdapter();

  public static JsonbAdapter[] adapters() {
    return new JsonbAdapter[]{
            idsProductIdAdapter(),
            isbnAdapter(),
            orderDateAdapter(),
            quantityAdapter()
        };
  }

  public static JsonbConfig config() {
    return new JsonbConfig().withAdapters(adapters());
  }

  public static JsonbAdapter<Ids.ProductId, String> idsProductIdAdapter() {
    return IDS_PRODUCT_ID_ADAPTER;
  }

  public static JsonbAdapter<Isbn, String> isbnAdapter() {
    return ISBN_ADAPTER;
  }

  public static JsonbAdapter<OrderDate, LocalDate> orderDateAdapter() {
    return ORDER_DATE_ADAPTER;
  }

  public static JsonbAdapter<Quantity, Integer> quantityAdapter() {
    return QUANTITY_ADAPTER;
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
