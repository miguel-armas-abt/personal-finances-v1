package io.github.miguelarmasabt.personal.finances.expenses;

import io.github.miguelarmasabt.config.MappingConfig;
import io.github.miguelarmasabt.personal.finances.expenses.categories.dto.request.ExpenseCategoryAssignmentRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.categories.dto.request.ExpenseCategoryRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.crud.dto.request.ExpenseSaveRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.crud.dto.request.ExpenseUpdateRequestDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(config = MappingConfig.class)
public interface ExpenseRestMapper {

  @Mapping(target = "detail.recipient", ignore = true)
  ExpenseSaveRequestDto toDto(io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseSaveRequestDto saveExpenseRequest);
  @Mapping(target = "detail.recipient", ignore = true)
  ExpenseUpdateRequestDto toDto(io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseUpdateRequestDto updateExpenseRequest);
  @Mapping(target = "overwriteExistingCategories", defaultValue = "true")
  ExpenseCategoryAssignmentRequestDto toDto(io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryAssignmentRequestDto expenseCategoryAssignmentRequest);

  ExpenseCategoryRequestDto toCategory(io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryCreate request);

  ExpenseCategoryRequestDto toCategory(io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryUpdate request);
}
