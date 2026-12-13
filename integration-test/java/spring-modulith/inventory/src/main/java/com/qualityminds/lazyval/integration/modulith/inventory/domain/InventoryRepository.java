package com.qualityminds.lazyval.integration.modulith.inventory.domain;

import com.qualityminds.lazyval.integration.shared.Isbn;

import java.util.List;

public interface InventoryRepository {
    List<StockItem> findByLocation(BinLocation location);

    StockItem findByIsbn(Isbn isbn);
}
