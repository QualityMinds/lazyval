package com.qualityminds.lazyval.integration.modulith.order;

import com.qualityminds.lazyval.integration.shared.Isbn;
import com.qualityminds.lazyval.integration.shared.Quantity;

import java.util.Objects;

/**
 * One ordered book and how many copies of it.
 */
public record OrderLine(Isbn isbn, Quantity quantity) {

    public OrderLine {
        Objects.requireNonNull(isbn, "isbn must not be null");
        Objects.requireNonNull(quantity, "quantity must not be null");
    }
}
