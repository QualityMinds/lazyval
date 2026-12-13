package com.qualityminds.lazyval.integration.modulith;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jdbc.core.convert.JdbcCustomConversions;
import org.springframework.data.jdbc.core.dialect.JdbcDialect;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

// manual registration until spring modulith support is ready
@Configuration
public class LazyvalSpringDataConfiguration {
  @Bean
  public JdbcCustomConversions jdbcCustomConversions(JdbcDialect dialect) {
    var orderConverters = com.qualityminds.lazyval.integration.modulith.order.boundary.persistence.LazyvalSpringDataConverters.forJdbc();
    var inventoryConverters = com.qualityminds.lazyval.integration.modulith.inventory.boundary.persistence.LazyvalSpringDataConverters.forJdbc();

    var converters = Stream.of(orderConverters, inventoryConverters)
            .flatMap(List::stream)
            .collect(Collectors.toSet());

    return JdbcCustomConversions.of(dialect, converters);
  }
}
