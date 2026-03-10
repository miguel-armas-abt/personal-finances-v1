package io.github.miguelarmasabt.personal.finances.expenses.categories.mapper;

import io.github.miguelarmasabt.config.MappingConfig;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.personal.finances.expenses.categories.dto.request.ExpenseCategoryRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.entity.ExpenseCategoryEntity;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryCurrency;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.math.BigDecimal;

@Mapper(config = MappingConfig.class)
public interface ExpenseCategoryMapper {

  @Mapping(target = "id", expression = "java(category.getId().toHexString())")
  @Mapping(target = "name", source = "category.name")
  @Mapping(target = "currency", source = "currency")
  @Mapping(target = "limit.amount", source = "category.limit")
  @Mapping(target = "budgetPeriod", source = "category.budgetPeriod", defaultValue = "MONTHLY")
  @Mapping(target = "budgetStart", ignore = true)
  @Mapping(target = "budgetEndExclusive", ignore = true)
  ExpenseCategoryResponse toCategory(ExpenseCategoryEntity category, CurrencyEntity currency);

  ExpenseCategoryCurrency toCurrency(CurrencyEntity currency);

  @Mapping(target = "id", ignore = true)
  @Mapping(target = "ownerId", ignore = true)
  ExpenseCategoryEntity toEntity(ExpenseCategoryRequestDto request);

  default ExpenseCategoryResponse withBalance(ExpenseCategoryResponse category, BigDecimal spent) {
    BigDecimal limit = new BigDecimal(category.getLimit().getAmount());
    category.getLimit().setBalance(limit.subtract(spent).toPlainString());
    category.getLimit().setIsExceeded(spent.compareTo(limit) > 0);
    return category;
  }
}
