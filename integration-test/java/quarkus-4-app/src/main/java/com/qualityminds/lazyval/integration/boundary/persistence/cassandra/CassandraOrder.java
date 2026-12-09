// Commented out: cassandra-quarkus does not support Quarkus 4 yet, see https://github.com/datastax/cassandra-quarkus/issues/288
// package com.qualityminds.lazyval.integration.boundary.persistence.cassandra;
//
// import com.datastax.oss.driver.api.mapper.annotations.CqlName;
// import com.datastax.oss.driver.api.mapper.annotations.Entity;
// import com.datastax.oss.driver.api.mapper.annotations.PartitionKey;
// import com.datastax.oss.driver.api.mapper.annotations.PropertyStrategy;
// import com.qualityminds.lazyval.integration.domain.OrderDate;
// import com.qualityminds.lazyval.integration.shared.CouponCode;
// import com.qualityminds.lazyval.integration.shared.EMail;
// import com.qualityminds.lazyval.integration.shared.Isbn;
// import com.qualityminds.lazyval.integration.shared.Quantity;
// import org.jspecify.annotations.Nullable;
//
// import java.util.Currency;
// import java.util.Objects;
// import java.util.UUID;
//
// @Entity
// @CqlName( "orders")
// @PropertyStrategy
// class CassandraOrder {
//     @PartitionKey
//     private UUID id;
//     private Isbn isbn;
//     private Quantity quantity;
//     private EMail email;
//     private Currency currency;
//     @CqlName("orderdate")
//     private OrderDate orderDate;
//     @CqlName("couponcode")
//     @Nullable
//     private CouponCode couponCode;
//
//     protected CassandraOrder() {}
//
//     public CassandraOrder(UUID id, Isbn isbn, Quantity quantity, EMail email, Currency currency, OrderDate orderDate, @Nullable CouponCode couponCode) {
//         this.id = id;
//         this.isbn = isbn;
//         this.quantity = quantity;
//         this.email = email;
//         this.currency = currency;
//         this.orderDate = orderDate;
//         this.couponCode = couponCode;
//     }
//
//     public UUID getId() {
//         return id;
//     }
//
//     public void setId(UUID id) {
//         this.id = id;
//     }
//
//     public Isbn getIsbn() {
//         return isbn;
//     }
//
//     public void setIsbn(Isbn isbn) {
//         this.isbn = isbn;
//     }
//
//     public Quantity getQuantity() {
//         return quantity;
//     }
//
//     public void setQuantity(Quantity quantity) {
//         this.quantity = quantity;
//     }
//
//     public EMail getEmail() {
//         return email;
//     }
//
//     public void setEmail(EMail email) {
//         this.email = email;
//     }
//
//     public Currency getCurrency() {
//         return currency;
//     }
//
//     public void setCurrency(Currency currency) {
//         this.currency = currency;
//     }
//
//     public OrderDate getOrderDate() {
//         return orderDate;
//     }
//
//     public void setOrderDate(OrderDate orderDate) {
//         this.orderDate = orderDate;
//     }
//
//     public @Nullable CouponCode getCouponCode() {
//         return couponCode;
//     }
//
//     public void setCouponCode(@Nullable CouponCode couponCode) {
//         this.couponCode = couponCode;
//     }
//
//     @Override
//     public boolean equals(Object o) {
//         if (o == null || getClass() != o.getClass()) return false;
//         CassandraOrder that = (CassandraOrder) o;
//         return Objects.equals(id, that.id);
//     }
//
//     @Override
//     public int hashCode() {
//         return Objects.hashCode(id);
//     }
// }
