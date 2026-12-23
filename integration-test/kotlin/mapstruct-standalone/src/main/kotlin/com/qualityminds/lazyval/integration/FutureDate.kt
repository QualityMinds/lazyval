package com.qualityminds.lazyval.integration

import com.qualityminds.lazyval.LazyValue
import java.time.LocalDate

@LazyValue
internal data class FutureDate(val date: LocalDate) {
    init {
        require(!LocalDate.now().isAfter(date)) { "date must be in the future" }
    }
}
