package com.qualityminds.lazyval.integration.modulith.inventory.application;

import com.qualityminds.lazyval.integration.modulith.inventory.domain.BinLocation;
import com.qualityminds.lazyval.integration.modulith.inventory.domain.InventoryRepository;
import com.qualityminds.lazyval.integration.modulith.inventory.domain.StockItem;
import com.qualityminds.lazyval.integration.shared.Isbn;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class Stocks {

    private final InventoryRepository inventoryRepository;

    public Stocks(InventoryRepository inventoryRepository) {
        this.inventoryRepository = inventoryRepository;
    }

    @Transactional(readOnly = true)
    public StockItem findByIsbn(Isbn isbn) {
        return inventoryRepository.findByIsbn(isbn);
    }

    @Transactional(readOnly = true)
    public List<StockItem> findByBinLocation(BinLocation location) {
        return inventoryRepository.findByLocation(location);
    }

}
