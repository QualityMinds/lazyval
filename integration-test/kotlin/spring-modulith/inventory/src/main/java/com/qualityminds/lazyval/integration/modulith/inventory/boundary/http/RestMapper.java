package com.qualityminds.lazyval.integration.modulith.inventory.boundary.http;

import com.qualityminds.lazyval.integration.modulith.inventory.LazyvalMapper;
import com.qualityminds.lazyval.integration.modulith.inventory.domain.StockItem;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper(uses = LazyvalMapper.class, implementationName = "InventoryRestMapperImpl")
public interface RestMapper {

    List<StockItemDto> toDto(List<StockItem> stockEntities);
    StockItemDto toDto(StockItem stockEntity);

}
