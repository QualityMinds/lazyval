package com.qualityminds.lazyval.integration.modulith.inventory.domain;

import com.qualityminds.lazyval.LazyValue;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Where a book is stored in the warehouse: aisle, rack and shelf, e.g. {@code A-03-2}.
 */
@LazyValue
public record BinLocation(String value) {

    private static final Pattern FORMAT = Pattern.compile("[A-Z]-\\d{2}-\\d");

    public BinLocation {
        Objects.requireNonNull(value, "bin location must not be null");
        if (!FORMAT.matcher(value).matches()) {
            throw new IllegalArgumentException("Bin location must look like A-03-2, was: " + value);
        }
    }
}
