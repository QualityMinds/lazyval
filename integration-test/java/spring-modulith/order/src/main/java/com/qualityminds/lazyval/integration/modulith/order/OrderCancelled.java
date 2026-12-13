package com.qualityminds.lazyval.integration.modulith.order;

import java.util.List;
import java.util.Objects;

/**
 * Published when a placed order has been canceled. Carries the lines, so that listeners can undo what they did
 * for {@link OrderPlaced} without asking the order module.
 */
public record OrderCancelled(OrderNumber orderNumber, List<OrderLine> lines) {

    public OrderCancelled {
        Objects.requireNonNull(orderNumber, "order number must not be null");
        lines = List.copyOf(lines);
    }
}
