package com.qualityminds.lazyval.integration.modulith.inventory.domain;

import com.qualityminds.lazyval.integration.shared.Isbn;
import com.qualityminds.lazyval.integration.shared.Quantity;

/**
 * Fewer copies of a book are in stock than an order line asks for.
 */
public class InsufficientStockException extends RuntimeException {

    private final Isbn isbn;
    private final Quantity requested;
    private final StockLevel available;

    public InsufficientStockException(Isbn isbn, Quantity requested, StockLevel available) {
        super("%d copies of %s requested, %d available".formatted(requested.value(), isbn.value(), available.value()));
        this.isbn = isbn;
        this.requested = requested;
        this.available = available;
    }

    public Isbn isbn() {
        return isbn;
    }

    public Quantity requested() {
        return requested;
    }

    public StockLevel available() {
        return available;
    }
}
