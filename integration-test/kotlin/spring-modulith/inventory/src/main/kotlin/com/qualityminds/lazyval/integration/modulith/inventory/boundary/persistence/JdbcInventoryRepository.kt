package com.qualityminds.lazyval.integration.modulith.inventory.boundary.persistence

import com.qualityminds.lazyval.integration.modulith.inventory.domain.InventoryRepository
import com.qualityminds.lazyval.integration.modulith.inventory.domain.StockItem
import com.qualityminds.lazyval.integration.shared.Isbn
import org.springframework.data.repository.Repository

/**
 * Extends the [Repository] marker rather than `CrudRepository`, so that only the operations declared by
 * [InventoryRepository] are available.
 */
internal interface JdbcInventoryRepository : InventoryRepository, Repository<StockItem, Isbn>
