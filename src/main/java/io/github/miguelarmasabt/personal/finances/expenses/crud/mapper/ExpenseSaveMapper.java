package io.github.miguelarmasabt.personal.finances.expenses.crud.mapper;

import io.github.miguelarmasabt.config.MappingConfig;
import io.github.miguelarmasabt.personal.finances.expenses.crud.dto.request.ExpenseSaveRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseEntity;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseSaveResponseDto;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.CategoryCatalog;
import io.github.miguelarmasabt.personal.finances.expenses.categories.mapper.ExpenseCategoryLinkMapper;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;


@Mapper(config = MappingConfig.class)
public interface ExpenseSaveMapper {

  @Mapping(target = "gmailMessageId", ignore = true)
  @Mapping(target = "detail.category", ignore = true)
  ExpenseEntity toEntity(String ownerId, ExpenseSaveRequestDto saveRequest);

  ExpenseSaveResponseDto toResponse(String expenseId);


  default ExpenseEntity toExpense(String ownerId, ExpenseSaveRequestDto request, String currency,
      CategoryCatalog catalog) {
    ExpenseEntity movement = toEntity(ownerId, request);
    movement.setCurrency(currency);
    ExpenseCategoryLinkMapper.attachById(movement.getDetail(), catalog);
    return movement;
  }
}
