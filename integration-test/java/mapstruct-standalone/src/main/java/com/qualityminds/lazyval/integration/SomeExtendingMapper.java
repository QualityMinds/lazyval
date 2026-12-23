package com.qualityminds.lazyval.integration;

import org.mapstruct.Mapper;

@Mapper
public interface SomeExtendingMapper extends LazyvalMapper {

    SomeDto toDto(Some some);
    Some toDomain(SomeDto dto);

}
