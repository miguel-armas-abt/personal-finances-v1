package io.github.miguelarmasabt.personal.finances.expenses.csv.mapper;

import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseEntity;
import io.github.miguelarmasabt.personal.finances.expenses.csv.dto.ExpenseCsvRowDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mapstruct.factory.Mappers;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class ImportExpenseCsvMapperTest {

  private final ImportExpenseCsvMapper mapper = Mappers.getMapper(ImportExpenseCsvMapper.class);

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {"gmail-100 | Coffee shop", " | "})
  @DisplayName("Given a CSV row, when importing, then retain the recipient only for Gmail expenses")
  void givenCsvRow_WhenImporting_ThenMapColumnsAndPreserveReceiptData(String gmailMessageId, String recipient) {
    // Arrange
    ExpenseCsvRowDto row = new ExpenseCsvRowDto(gmailMessageId, "2026-07-10T15:30:00Z", "BBVA_EXPENSES_DEBIT_CARD",
        "PEN", new BigDecimal("25.50"), "Groceries", "Latte", "Coffee shop");

    // Act
    ExpenseEntity expense = mapper.toExpense("owner", row);

    // Assert
    assertThat(expense.getOwnerId()).isEqualTo("owner");
    assertThat(expense.getGmailMessageId()).isEqualTo(gmailMessageId);
    assertThat(expense.getDate()).isEqualTo(Instant.parse("2026-07-10T15:30:00Z"));
    assertThat(expense.getCurrency()).isEqualTo("PEN");
    assertThat(expense.getAmount()).isEqualByComparingTo("25.50");
    assertThat(expense.getDetail().getCategory()).isEqualTo("Groceries");
    assertThat(expense.getDetail().getComments()).isEqualTo("Latte");
    assertThat(expense.getDetail().getSource()).isEqualTo("BBVA_EXPENSES_DEBIT_CARD");
    assertThat(expense.getDetail().getRecipient()).isEqualTo(recipient);
  }
}
