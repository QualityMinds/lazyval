package com.qualityminds.lazyval.integration.modulith.order;

import java.util.Objects;

/**
 * Thrown by a listener of {@link OrderPlaced} that cannot accept the order, e.g. because a book is out of stock.
 * <p>
 * It belongs to the order module, so that listening modules depend on the order module and not the other way
 * around: Spring Modulith rejects cycles between modules.
 */
public class OrderRejectedException extends RuntimeException {

    private final OrderNumber orderNumber;

    public OrderRejectedException(OrderNumber orderNumber, String reason) {
        super("Order %s rejected: %s".formatted(Objects.requireNonNull(orderNumber).value(), reason));
        this.orderNumber = orderNumber;
    }

    public OrderNumber orderNumber() {
        return orderNumber;
    }
}
