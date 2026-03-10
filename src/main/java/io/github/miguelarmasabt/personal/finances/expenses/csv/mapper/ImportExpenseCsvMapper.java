package io.github.miguelarmasabt.personal.finances.expenses.csv.mapper;

import io.github.miguelarmasabt.config.MappingConfig;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseEntity;
import io.github.miguelarmasabt.personal.finances.expenses.csv.dto.ExpenseCsvRowDto;
import org.apache.commons.lang3.StringUtils;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.AfterMapping;
import org.mapstruct.MappingTarget;

@Mapper(config = MappingConfig.class)
public interface ImportExpenseCsvMapper {

  @Mapping(target = "detail.category", source = "row.category")
  @Mapping(target = "detail.comments", source = "row.comments")
  @Mapping(target = "detail.recipient", ignore = true)
  @Mapping(target = "detail.source", source = "row.source")
  ExpenseEntity toExpense(String ownerId, ExpenseCsvRowDto row);

  @AfterMapping
  default void retainImportedRecipient(ExpenseCsvRowDto row, @MappingTarget ExpenseEntity document) {
    if (StringUtils.isNotBlank(row.getGmailMessageId())) {
      document.getDetail().setRecipient(row.getRecipient());
    }
  }
}
