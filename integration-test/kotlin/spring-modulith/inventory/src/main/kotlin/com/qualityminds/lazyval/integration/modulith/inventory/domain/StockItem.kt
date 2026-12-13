package com.qualityminds.lazyval.integration.modulith.inventory.domain

import com.qualityminds.lazyval.integration.shared.Isbn
import com.qualityminds.lazyval.integration.shared.Quantity
import org.springframework.data.annotation.Id
import org.springframework.data.annotation.Version

/**
 * The stock of one book in the warehouse, identified by its ISBN.
 */
internal data class StockItem(
    @Id val isbn: Isbn,
    val available: StockLevel,
    val location: BinLocation,
    @Version val version: Int,
) {

    /**
     * Another goods receipt for a book that is already stocked.
     */
    fun restock(quantity: Quantity) = copy(available = available + quantity, version = version + 1)

    /**
     * Takes copies for an order line.
     *
     * @throws InsufficientStockException if fewer copies are available
     */
    fun allocate(quantity: Quantity): StockItem {
        if (!available.covers(quantity)) throw InsufficientStockException(isbn, quantity, available)
        return copy(available = available - quantity, version = version + 1)
    }

    /**
     * Puts copies back, e.g. when an order is canceled.
     */
    fun release(quantity: Quantity) = copy(available = available + quantity, version = version + 1)

    companion object {
        /**
         * The first goods receipt for a book.
         */
        fun receive(isbn: Isbn, quantity: Quantity, location: BinLocation) =
            StockItem(isbn, StockLevel(quantity.value.value), location, version = 0)
    }
}
