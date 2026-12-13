package com.qualityminds.lazyval.integration.modulith.order.boundary.persistence

import com.qualityminds.lazyval.integration.modulith.order.OrderNumber
import com.qualityminds.lazyval.integration.modulith.order.domain.Order
import com.qualityminds.lazyval.integration.modulith.order.domain.OrderRepository
import com.qualityminds.lazyval.integration.shared.Isbn
import org.springframework.data.jdbc.repository.query.Query
import org.springframework.data.repository.Repository

/**
 * Extends the [Repository] marker rather than `CrudRepository`, so that only the operations declared by
 * [OrderRepository] are available.
 */
internal interface JdbcOrderRepository : OrderRepository, Repository<Order, OrderNumber> {

    // the ISBN belongs to the order lines, and derived queries cannot reach into a collection
    @Query(
        """
        SELECT * FROM "ORDER" o
        WHERE EXISTS (SELECT 1 FROM "ORDER_LINE" l WHERE l."ORDER" = o."NUMBER" AND l."ISBN" = :isbn)
        """
    )
    override fun findByIsbn(isbn: Isbn): List<Order>
}
