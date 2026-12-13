package com.qualityminds.lazyval.integration.modulith.inventory.domain;

import com.qualityminds.lazyval.integration.shared.Isbn;

import java.util.Optional;

public interface StockRepository {

    void save(StockItem item);

    Optional<StockItem> findByIsbn(Isbn isbn);
}
