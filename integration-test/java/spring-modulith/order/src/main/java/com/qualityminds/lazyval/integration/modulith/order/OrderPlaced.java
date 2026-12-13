package com.qualityminds.lazyval.integration.modulith.order;

import com.qualityminds.lazyval.integration.shared.EMail;

import java.util.List;
import java.util.Objects;

/**
 * Published when a customer has placed an order.
 * <p>
 * Synchronous listeners run in the transaction that places the order. A listener that cannot accept the order
 * throws {@link OrderRejectedException}, which rolls the whole placement back.
 */
public record OrderPlaced(OrderNumber orderNumber, EMail customer, List<OrderLine> lines) {

    public OrderPlaced {
        Objects.requireNonNull(orderNumber, "order number must not be null");
        Objects.requireNonNull(customer, "customer must not be null");
        lines = List.copyOf(lines);
    }
}
