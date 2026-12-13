package com.qualityminds.lazyval.integration.modulith.inventory.boundary.http;

import com.qualityminds.lazyval.integration.modulith.inventory.application.Stocks;
import com.qualityminds.lazyval.integration.modulith.inventory.domain.BinLocation;
import com.qualityminds.lazyval.integration.shared.Isbn;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class InventoryController {

    private final Stocks stocks;
    private final RestMapper mapper;

    public InventoryController(Stocks stocks, RestMapper mapper) {
        this.stocks = stocks;
        this.mapper = mapper;
    }

    @GetMapping("/stocks/{isbn}")
    public StockItemDto getOrder(@PathVariable Isbn isbn){
        return mapper.toDto(stocks.findByIsbn(isbn));
    }

    @GetMapping("/stocks/")
    public List<StockItemDto> getOrdersByIsbn(@RequestParam BinLocation location){
        return mapper.toDto(stocks.findByBinLocation(location));
    }
}
