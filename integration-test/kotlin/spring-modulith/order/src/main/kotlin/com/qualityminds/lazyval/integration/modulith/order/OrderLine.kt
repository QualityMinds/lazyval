package com.qualityminds.lazyval.integration.modulith.order

import com.qualityminds.lazyval.integration.shared.Isbn
import com.qualityminds.lazyval.integration.shared.Quantity

/**
 * One ordered book and how many copies of it.
 */
data class OrderLine(val isbn: Isbn, val quantity: Quantity)
