package com.qualityminds.lazyval.integration.modulith.inventory.domain

import com.qualityminds.lazyval.integration.shared.Isbn

internal interface InventoryRepository {

    fun findByLocation(location: BinLocation): List<StockItem>

    fun findByIsbn(isbn: Isbn): StockItem?
}
