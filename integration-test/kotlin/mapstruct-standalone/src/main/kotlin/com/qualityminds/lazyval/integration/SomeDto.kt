package com.qualityminds.lazyval.integration

import java.time.LocalDate

internal open class SomeDto {
    open var email: String? = null
    open var quantity: Int = 0
    open var date: LocalDate? = null
}
