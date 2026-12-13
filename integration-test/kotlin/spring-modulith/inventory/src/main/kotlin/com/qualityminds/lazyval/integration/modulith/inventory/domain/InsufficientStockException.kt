package com.qualityminds.lazyval.integration.modulith.inventory.domain

import com.qualityminds.lazyval.integration.shared.Isbn
import com.qualityminds.lazyval.integration.shared.Quantity

/**
 * Fewer copies of a book are in stock than an order line asks for.
 */
internal class InsufficientStockException(val isbn: Isbn, val requested: Quantity, val available: StockLevel) :
    RuntimeException("${requested.value.value} copies of ${isbn.value} requested, ${available.value} available")
