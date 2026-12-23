package com.qualityminds.lazyval.integration;

import com.qualityminds.lazyval.integration.shared.EMail;
import com.qualityminds.lazyval.integration.shared.Quantity;

import java.util.Objects;

public record Some(EMail email, Quantity quantity, FutureDate date) {
    public Some {
        Objects.requireNonNull(email);
        Objects.requireNonNull(quantity);
        Objects.requireNonNull(date);
    }
}
