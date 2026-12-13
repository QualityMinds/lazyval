package com.qualityminds.lazyval.integration.modulith.order.boundary.http;

import com.qualityminds.lazyval.integration.modulith.order.OrderLine;
import com.qualityminds.lazyval.integration.shared.EMail;

import java.util.List;

public class CreateOrderDto {
    public EMail customer;
    public List<OrderLine> lines;
}
