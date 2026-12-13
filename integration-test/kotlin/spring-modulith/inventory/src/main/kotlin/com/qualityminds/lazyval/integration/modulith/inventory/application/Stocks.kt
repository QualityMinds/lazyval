package com.qualityminds.lazyval.integration.modulith.inventory.application

import com.qualityminds.lazyval.integration.modulith.inventory.domain.BinLocation
import com.qualityminds.lazyval.integration.modulith.inventory.domain.InventoryRepository
import com.qualityminds.lazyval.integration.modulith.inventory.domain.StockItem
import com.qualityminds.lazyval.integration.shared.Isbn
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
internal class Stocks(private val inventoryRepository: InventoryRepository) {

    @Transactional(readOnly = true)
    fun findByIsbn(isbn: Isbn): StockItem? = inventoryRepository.findByIsbn(isbn)

    @Transactional(readOnly = true)
    fun findByBinLocation(location: BinLocation): List<StockItem> = inventoryRepository.findByLocation(location)
}
