package io.github.miguelarmasabt.personal.finances.expenses.crud.mapper;

import io.github.miguelarmasabt.config.MappingConfig;
import io.github.miguelarmasabt.personal.finances.expenses.crud.dto.request.ExpenseSaveRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.entity.ExpenseEntity;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseSaveResponseDto;
import io.github.miguelarmasabt.personal.finances.expenses.sync.dto.response.ExtractExpenseResponseDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(config = MappingConfig.class)
public interface ExpenseSaveMapper {

  @Mapping(target = "detail.category", ignore = true)
  ExpenseEntity toEntity(String ownerId, ExpenseSaveRequestDto saveRequest);

  ExpenseSaveResponseDto toResponse(String expenseId);

  ExpenseEntity toEntityFromExtracted(String ownerId, ExtractExpenseResponseDto extractedExpense);
}
