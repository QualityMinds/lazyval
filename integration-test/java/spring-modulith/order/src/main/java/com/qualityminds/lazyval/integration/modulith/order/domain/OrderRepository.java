package com.qualityminds.lazyval.integration.modulith.order.domain;

import com.qualityminds.lazyval.integration.modulith.order.OrderNumber;
import com.qualityminds.lazyval.integration.shared.Isbn;

import java.util.List;
import java.util.Optional;

public interface OrderRepository {

    void save(Order order);

    Optional<Order> findByNumber(OrderNumber number);

    List<Order> findByIsbn(Isbn isbn);
}
