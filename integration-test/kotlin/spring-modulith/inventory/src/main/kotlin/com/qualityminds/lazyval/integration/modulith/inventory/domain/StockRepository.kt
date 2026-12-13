package com.qualityminds.lazyval.integration.modulith.inventory.domain

import com.qualityminds.lazyval.integration.shared.Isbn

internal interface StockRepository {

    fun save(item: StockItem)

    fun findByIsbn(isbn: Isbn): StockItem?
}
