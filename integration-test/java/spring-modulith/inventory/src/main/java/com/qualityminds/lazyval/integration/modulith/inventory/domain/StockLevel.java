package com.qualityminds.lazyval.integration.modulith.inventory.domain;

import com.qualityminds.lazyval.LazyValue;
import com.qualityminds.lazyval.integration.shared.Quantity;

/**
 * How many copies of a book are available. Unlike {@link Quantity} it can be zero.
 */
@LazyValue
public record StockLevel(int value) {

    public StockLevel {
        if (value < 0) {
            throw new IllegalArgumentException("Stock level must not be negative, was: " + value);
        }
    }

    public boolean covers(Quantity quantity) {
        return value >= quantity.value();
    }

    public StockLevel plus(Quantity quantity) {
        return new StockLevel(Math.addExact(value, quantity.value()));
    }

    public StockLevel minus(Quantity quantity) {
        return new StockLevel(value - quantity.value());
    }
}
