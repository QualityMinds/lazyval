package com.qualityminds.lazyval.integration.modulith.order.boundary.http;

import com.qualityminds.lazyval.integration.modulith.order.OrderLine;
import com.qualityminds.lazyval.integration.modulith.order.OrderNumber;
import com.qualityminds.lazyval.integration.modulith.order.domain.OrderDate;
import com.qualityminds.lazyval.integration.modulith.order.domain.OrderStatus;
import com.qualityminds.lazyval.integration.shared.EMail;

import java.util.List;

public class OrderDto {
    public OrderNumber number;
    public EMail customer;
    public OrderDate placedOn;
    public OrderStatus status;
    public List<OrderLine> lines;
}
