package com.qualityminds.lazyval.integration.modulith.inventory.boundary.http

import com.qualityminds.lazyval.integration.modulith.inventory.application.Stocks
import com.qualityminds.lazyval.integration.modulith.inventory.domain.BinLocation
import com.qualityminds.lazyval.integration.shared.Isbn
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
internal class InventoryController(private val stocks: Stocks, private val mapper: RestMapper) {

    @GetMapping("/stocks/{isbn}")
    fun getStock(@PathVariable isbn: Isbn): StockItemDto? =
        stocks.findByIsbn(isbn)?.let(mapper::toDto)

    @GetMapping("/stocks/")
    fun getStocksByLocation(@RequestParam location: BinLocation): List<StockItemDto> =
        mapper.toDto(stocks.findByBinLocation(location))
}
