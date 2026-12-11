// Commented out: cassandra-quarkus does not support Quarkus 4 yet, see https://github.com/datastax/cassandra-quarkus/issues/288
// package com.qualityminds.lazyval.integration.boundary.persistence.cassandra;
//
// import com.qualityminds.lazyval.integration.domain.Order;
// import org.mapstruct.Mapper;
//
// import java.util.List;
//
// @Mapper
// interface CassandraMapper {
//
//     Order toDomain(CassandraOrder order);
//     List<Order> toDomain(List<CassandraOrder> orders);
//
//     CassandraOrder toDB(Order order);
//
// }
