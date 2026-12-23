package com.qualityminds.lazyval.integration;

import com.qualityminds.lazyval.LazyValue;

import java.time.LocalDate;

@LazyValue
public record FutureDate(LocalDate date) {
    public FutureDate {
        if(LocalDate.now().isAfter(date)){
            throw new IllegalArgumentException("date must be in the future");
        }
    }
}
