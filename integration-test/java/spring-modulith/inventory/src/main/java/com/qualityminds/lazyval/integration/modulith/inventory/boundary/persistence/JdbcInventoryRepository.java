package com.qualityminds.lazyval.integration.modulith.inventory.boundary.persistence;

import com.qualityminds.lazyval.integration.modulith.inventory.domain.InventoryRepository;
import com.qualityminds.lazyval.integration.modulith.inventory.domain.StockItem;
import com.qualityminds.lazyval.integration.shared.Isbn;
import org.springframework.data.repository.Repository;

/**
 * Extends the {@link Repository} marker rather than {@code CrudRepository}, so that only the operations declared by
 * {@link InventoryRepository} are available.
 */
interface JdbcInventoryRepository extends InventoryRepository, Repository<StockItem, Isbn> {
}
