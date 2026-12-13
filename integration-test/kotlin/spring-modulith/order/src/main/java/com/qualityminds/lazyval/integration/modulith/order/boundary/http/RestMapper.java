package com.qualityminds.lazyval.integration.modulith.order.boundary.http;

import com.qualityminds.lazyval.integration.modulith.order.LazyvalMapper;
import com.qualityminds.lazyval.integration.modulith.order.application.Orders;
import com.qualityminds.lazyval.integration.modulith.order.domain.Order;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper(uses = {LazyvalMapper.class}, implementationName = "OrderRestMapperImpl")
public interface RestMapper {

    Orders.CreateOrder toDomain(CreateOrderDto dto);
    List<OrderDto> toDto(List<Order> orderEntity);
    OrderDto toDto(Order orderEntity);
}
