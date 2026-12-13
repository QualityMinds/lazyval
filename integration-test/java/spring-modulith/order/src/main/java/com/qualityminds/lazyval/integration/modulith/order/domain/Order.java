package com.qualityminds.lazyval.integration.modulith.order.domain;

import com.qualityminds.lazyval.integration.modulith.order.OrderCancelled;
import com.qualityminds.lazyval.integration.modulith.order.OrderLine;
import com.qualityminds.lazyval.integration.modulith.order.OrderNumber;
import com.qualityminds.lazyval.integration.modulith.order.OrderPlaced;
import com.qualityminds.lazyval.integration.shared.EMail;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;

import java.util.List;
import java.util.Objects;

/**
 * The order aggregate: a customer's books, from placement to cancellation.
 *
 * @param version {@code null} until first saved. The order number is assigned by the domain, so this is how
 *                Spring Data tells a new order (insert) from an existing one (update).
 */
public record Order(@Id OrderNumber number, EMail customer, OrderDate placedOn, OrderStatus status,
                    List<OrderLine> lines, @Version @Nullable Integer version) {

    public Order {
        Objects.requireNonNull(number, "number must not be null");
        Objects.requireNonNull(customer, "customer must not be null");
        Objects.requireNonNull(placedOn, "placedOn must not be null");
        Objects.requireNonNull(status, "status must not be null");
        if (lines == null || lines.isEmpty()) {
            throw new IllegalArgumentException("An order needs at least one line");
        }
        lines = List.copyOf(lines);
    }

    public static Order place(EMail customer, List<OrderLine> lines) {
        return new Order(OrderNumber.random(), customer, OrderDate.today(), OrderStatus.PLACED, lines, null);
    }

    public Order cancel() {
        if (status != OrderStatus.PLACED) {
            throw new IllegalStateException("Order %s is %s and cannot be cancelled".formatted(number.value(), status));
        }
        return new Order(number, customer, placedOn, OrderStatus.CANCELLED, lines, version);
    }

    public OrderPlaced placed() {
        return new OrderPlaced(number, customer, lines);
    }

    public OrderCancelled cancelled() {
        return new OrderCancelled(number, lines);
    }
}
