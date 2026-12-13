package com.qualityminds.lazyval.integration.modulith.order;

import com.qualityminds.lazyval.LazyValue;

import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

/**
 * Identifies an order towards customers and other modules, e.g. {@code ORD-4F2A9C1B}.
 */
@LazyValue
public record OrderNumber(String value) {

    private static final Pattern FORMAT = Pattern.compile("ORD-[0-9A-F]{8}");

    public OrderNumber {
        Objects.requireNonNull(value, "order number must not be null");
        if (!FORMAT.matcher(value).matches()) {
            throw new IllegalArgumentException("Order number must look like ORD-4F2A9C1B, was: " + value);
        }
    }

    public static OrderNumber random() {
        return new OrderNumber("ORD-%08X".formatted(ThreadLocalRandom.current().nextInt()));
    }
}
