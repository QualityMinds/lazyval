package test;

import scenarios.java.Ids;
import scenarios.java.Isbn;
import scenarios.java.OrderDate;
import scenarios.java.Quantity;

import javax.annotation.processing.Generated;
import java.time.LocalDate;

@Generated("com.qualityminds.lazyval.processor.internal.codegen.MapstructGenerator")
public interface LazyvalMapper {
  static String mapIdsProductIdToString(Ids.ProductId type) {
    if(type == null) {
      return null;
    }
    return type.value();
  }

  static Ids.ProductId mapStringToIdsProductId(String value) {
    if(value == null) {
      return null;
    }
    return Ids.ProductId.of(value);
  }

  static String mapIsbnToString(Isbn type) {
    if(type == null) {
      return null;
    }
    return type.getValue();
  }

  static Isbn mapStringToIsbn(String value) {
    if(value == null) {
      return null;
    }
    return Isbn.parse(value);
  }

  static LocalDate mapOrderDateToLocalDate(OrderDate type) {
    if(type == null) {
      return null;
    }
    return type.value();
  }

  static OrderDate mapLocalDateToOrderDate(LocalDate value) {
    if(value == null) {
      return null;
    }
    return new OrderDate(value);
  }

  static int mapQuantityToInt(Quantity type) {
    return type.value();
  }

  static Quantity mapIntToQuantity(int value) {
    return Quantity.of(value);
  }
}
