package io.github.miguelarmasabt.personal.finances.expenses.crud.mapper;

import io.github.miguelarmasabt.config.MappingConfig;
import io.github.miguelarmasabt.personal.finances.expenses.crud.dto.request.ExpenseSaveRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.entity.ExpenseEntity;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseSaveResponseDto;
import io.github.miguelarmasabt.personal.finances.expenses.sync.dto.response.ExtractExpenseResponseDto;
import org.apache.commons.lang3.StringUtils;
import org.mapstruct.AfterMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import java.util.Objects;

@Mapper(config = MappingConfig.class)
public interface ExpenseSaveMapper {

  @Mapping(target = "detail.category", ignore = true)
  ExpenseEntity toEntity(String ownerId, ExpenseSaveRequestDto saveRequest);

  @AfterMapping
  default void discardRecipientWithoutGmail(ExpenseSaveRequestDto request, @MappingTarget ExpenseEntity expense) {
    if (StringUtils.isBlank(request.getGmailMessageId()) && Objects.nonNull(expense.getDetail())) {
      expense.getDetail().setRecipient(null);
    }
  }

  ExpenseSaveResponseDto toResponse(String expenseId);

  ExpenseEntity toEntityFromExtracted(String ownerId, ExtractExpenseResponseDto extractedExpense);
}
