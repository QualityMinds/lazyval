package com.qualityminds.lazyval.integration.modulith

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.data.jdbc.core.convert.JdbcCustomConversions
import org.springframework.data.jdbc.core.dialect.JdbcDialect
import com.qualityminds.lazyval.integration.modulith.inventory.boundary.persistence.LazyvalSpringDataConverters as InventoryConverters
import com.qualityminds.lazyval.integration.modulith.order.boundary.persistence.LazyvalSpringDataConverters as OrderConverters

// manual registration until spring modulith support is ready
@Configuration
internal class LazyvalSpringDataConfiguration {

    @Bean
    fun jdbcCustomConversions(dialect: JdbcDialect): JdbcCustomConversions =
        JdbcCustomConversions.of(dialect, OrderConverters.forJdbc() + InventoryConverters.forJdbc())
}
