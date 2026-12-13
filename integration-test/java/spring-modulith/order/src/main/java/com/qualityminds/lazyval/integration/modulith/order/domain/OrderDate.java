package com.qualityminds.lazyval.integration.modulith.order.domain;

import com.qualityminds.lazyval.LazyValue;

import java.time.LocalDate;
import java.util.Objects;

/**
 * The day an order was placed.
 */
@LazyValue
public record OrderDate(LocalDate value) {

    public OrderDate {
        Objects.requireNonNull(value, "Order date must not be null");
        if (value.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Order date must not be in the future");
        }
    }

    public static OrderDate today() {
        return new OrderDate(LocalDate.now());
    }
}
