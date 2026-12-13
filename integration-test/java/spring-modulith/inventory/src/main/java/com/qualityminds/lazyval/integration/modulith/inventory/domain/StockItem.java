package com.qualityminds.lazyval.integration.modulith.inventory.domain;

import com.qualityminds.lazyval.integration.shared.Isbn;
import com.qualityminds.lazyval.integration.shared.Quantity;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

import java.util.Objects;

/**
 * The stock of one book in the warehouse, identified by its ISBN.
 */
public record StockItem(@Id Isbn isbn, StockLevel available, BinLocation location, @Version Integer version) {

    public StockItem {
        Objects.requireNonNull(isbn, "isbn must not be null");
        Objects.requireNonNull(available, "available must not be null");
        Objects.requireNonNull(location, "location must not be null");
    }

    /**
     * The first goods receipt for a book.
     */
    public static StockItem receive(Isbn isbn, Quantity quantity, BinLocation location) {
        return new StockItem(isbn, new StockLevel(quantity.value()), location, 0);
    }

    /**
     * Another goods receipt for a book that is already stocked.
     */
    public StockItem restock(Quantity quantity) {
        return new StockItem(isbn, available.plus(quantity), location, version+1);
    }

    /**
     * Takes copies for an order line.
     *
     * @throws InsufficientStockException if fewer copies are available
     */
    public StockItem allocate(Quantity quantity) {
        if (!available.covers(quantity)) {
            throw new InsufficientStockException(isbn, quantity, available);
        }
        return new StockItem(isbn, available.minus(quantity), location, version+1);
    }

    /**
     * Puts copies back, e.g. when an order is canceled.
     */
    public StockItem release(Quantity quantity) {
        return new StockItem(isbn, available.plus(quantity), location, version+1);
    }
}
