package com.qualityminds.lazyval.integration.boundary.persistence.cassandra

import com.qualityminds.lazyval.integration.shared.Isbn
import org.springframework.data.cassandra.repository.CassandraRepository
import org.springframework.data.cassandra.repository.Query
import org.springframework.stereotype.Repository
import java.util.*

@Repository
internal interface CassandraSpringDataRepository : CassandraRepository<CassandraOrder, UUID> {

    @Query("SELECT * FROM orders WHERE isbn = ?0 ALLOW FILTERING")
    fun findByIsbn(isbn: Isbn): List<CassandraOrder>
}
