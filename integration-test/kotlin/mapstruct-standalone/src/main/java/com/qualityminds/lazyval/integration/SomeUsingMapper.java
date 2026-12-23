package com.qualityminds.lazyval.integration;

import org.mapstruct.Mapper;

@Mapper (uses = LazyvalMapper.class)
public interface SomeUsingMapper {

    SomeDto toDto(Some some);
    Some toDomain(SomeDto dto);

}
