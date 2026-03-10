package io.github.miguelarmasabt.personal.finances.expenses.crud.mapper;

import io.github.miguelarmasabt.config.MappingConfig;
import io.github.miguelarmasabt.personal.finances.expenses.crud.dto.request.ExpenseUpdateRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseEntity;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.CategoryCatalog;
import io.github.miguelarmasabt.personal.finances.expenses.categories.mapper.ExpenseCategoryLinkMapper;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(config = MappingConfig.class)
public interface ExpenseUpdateMapper {

  @Mapping(target = "detail.category", ignore = true)
  ExpenseEntity toUpdateEntity(String ownerId, ExpenseUpdateRequestDto updateRequest);


  default ExpenseEntity toExpense(String ownerId, ExpenseUpdateRequestDto request, String currency,
      ExpenseEntity existing, CategoryCatalog catalog) {
    ExpenseEntity movement = toUpdateEntity(ownerId, request);
    movement.setCurrency(currency);
    ExpenseCategoryLinkMapper.prepareUpdate(movement.getDetail(), existing.getDetail(), catalog);
    return movement;
  }
}
