package io.github.miguelarmasabt.personal.finances.catalog.currency.mapper;

import io.github.miguelarmasabt.config.MappingConfig;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.CurrencyDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(config = MappingConfig.class)
public interface CurrencyMapper {
  @Mapping(target = "default", source = "defaultCurrency")
  CurrencyDto toDto(CurrencyEntity currency);

  List<CurrencyDto> toDto(List<CurrencyEntity> currencies);
}
