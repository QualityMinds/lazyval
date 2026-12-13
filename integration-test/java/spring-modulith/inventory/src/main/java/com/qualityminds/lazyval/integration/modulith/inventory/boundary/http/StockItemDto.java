package com.qualityminds.lazyval.integration.modulith.inventory.boundary.http;

import com.qualityminds.lazyval.integration.modulith.inventory.domain.BinLocation;
import com.qualityminds.lazyval.integration.modulith.inventory.domain.StockLevel;
import com.qualityminds.lazyval.integration.shared.Isbn;

public class StockItemDto {
    public Isbn isbn;
    public StockLevel available;
    public BinLocation location;
}
