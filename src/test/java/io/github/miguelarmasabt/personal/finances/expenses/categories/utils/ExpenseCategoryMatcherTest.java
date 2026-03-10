package io.github.miguelarmasabt.personal.finances.expenses.categories.utils;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.miguelarmasabt.personal.finances.expenses.categories.mapper.ExpenseCategoryAssignmentMapper;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.AssignableExpenseCategories;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.CategoryMatch;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryResponse;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseEntity;
import io.github.miguelarmasabt.tools.JsonSerializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mapstruct.factory.Mappers;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class ExpenseCategoryMatcherTest {

  private static final JsonSerializer JSON_SERIALIZER = new JsonSerializer(new ObjectMapper());

  @ParameterizedTest
  @DisplayName("Given category rules, when matching an expense, then apply every configured condition and rule priority")
  @CsvSource(value = {
      "JUAN PABLO NAVARRETE NAVARRO | 1.50 | PEN | 2026-12-09T17:00:00Z | ENTRETENIMIENTO",
      "JUAN PABLO NAVARRETE NAVARRO | 1.00 | PEN | 2026-12-08T17:00:00Z | ENTRETENIMIENTO",
      "Taxi | 6.00 | PEN | 2026-12-07T13:00:00Z | TRANSPORTE",
      "Taxi | 10.000 | PEN | 2026-12-07T14:15:59Z | TRANSPORTE",
      "pago a JOSE | 8 | PEN | 2026-12-07T13:30:00Z | OTROS",
      "Taxi | 10.01 | PEN | 2026-12-07T13:30:00Z | OTROS",
      "Taxi | 8 | USD | 2026-12-07T13:30:00Z |",
      "Taxi | 8 | PEN | 2026-12-08T13:30:00Z | OTROS",
      "Taxi | 8 | PEN | 2026-12-07T14:16:00Z | OTROS",
      " | 5 | PEN | 2026-12-08T04:00:00Z | NOCHE",
      " | 3 | PEN | 2026-12-08T06:00:00Z |",
      " | 5 | PEN | 2026-12-07T06:00:00Z | NOCHE",
      "Pago isil | 10 | PEN | 2026-12-07T13:00:00Z | EDUCACION",
      "UNIVERSIDAD IDEAL | 2 | PEN | 2026-12-07T13:00:00Z | EDUCACION",
      "Universidad Ideal anulado | 2 | PEN | 2026-12-07T13:00:00Z |",
      "Taxi | 3 | PEN | 2026-12-07T13:00:00Z |",
      "Taxi | 12 | PEN | 2026-12-07T13:00:00Z | OTROS",
      "Taxi | 12 | USD | 2026-12-07T13:00:00Z | DÓLARES"
  }, delimiter = '|')
  void givenCategoryRules_WhenMatchExpense_ThenApplyConfiguredConditionsAndPriority(
      String recipient, String amount, String currency, String date, String category) {
    // Arrange
    List<ExpenseCategoryResponse> categories = JSON_SERIALIZER.readListFromFile(
        "fixtures/expenses/categories/MatchingExpenseCategories.json", ExpenseCategoryResponse.class);
    AssignableExpenseCategories settings = new AssignableExpenseCategories("PEN", categories, java.time.ZoneId.of("America/Lima"));

    // Act
    Optional<String> actual = ExpenseCategoryMatcher.resolveCategory(
        recipient, new BigDecimal(amount), currency, Instant.parse(date), settings);

    // Assert
    assertThat(actual).isEqualTo(Optional.ofNullable(category));
  }

  @ParameterizedTest
  @DisplayName("Given amount bounds, when validating, then reject invalid values")
  @CsvSource(value = {
      "0 | 10 | false",
      "11 | 10 | false",
      "1 | 10 | true",
  }, delimiter = '|')
  void givenBounds_WhenValidate_ThenRejectInvalidValues(
      String lower, String upper, boolean expected) {
    // Arrange
    CategoryMatch matching = new CategoryMatch();
    CategoryMatch.Amount amount = new CategoryMatch.Amount();
    amount.setOperator("BETWEEN");
    amount.setValue(new BigDecimal(lower));
    amount.setUpperValue(new BigDecimal(upper));
    matching.setAmount(amount);

    // Act
    boolean actual = matching.hasValidBounds();

    // Assert
    assertThat(actual).isEqualTo(expected);
  }

  @ParameterizedTest
  @DisplayName("Given a matched expense, when applying categories, then honor the overwrite choice")
  @CsvSource(value = {
      "Entretenimiento | false |",
      "entretenimiento | true | ENTRETENIMIENTO",
      "ENTRETENIMIENTO | true |",
      "OTRA | false |",
      "OTRA | true | ENTRETENIMIENTO"
  }, delimiter = '|')
  void givenMatchingExpense_WhenAssignCategory_ThenHonorOverwriteChoice(
      String currentCategory, boolean overwrite, String expected) {
    // Arrange
    List<ExpenseCategoryResponse> categories = JSON_SERIALIZER.readListFromFile(
        "fixtures/expenses/categories/MatchingExpenseCategories.json", ExpenseCategoryResponse.class);
    ExpenseCategoryAssignmentMapper mapper = Mappers.getMapper(ExpenseCategoryAssignmentMapper.class);
    ExpenseEntity expense = new ExpenseEntity();
    expense.setCurrency("PEN");
    expense.setAmount(new BigDecimal("1.50"));
    expense.setDate(Instant.parse("2026-12-09T17:00:00Z"));
    ExpenseEntity.Detail detail = new ExpenseEntity.Detail();
    detail.setRecipient("JUAN PABLO NAVARRETE NAVARRO");
    detail.setCategory(currentCategory);
    expense.setDetail(detail);

    // Act
    Optional<ExpenseEntity> result = mapper.assignCategory(
        expense, new AssignableExpenseCategories("PEN", categories, java.time.ZoneId.of("America/Lima")), overwrite);

    // Assert
    assertThat(result.map(updated -> updated.getDetail().getCategory())).isEqualTo(Optional.ofNullable(expected));
  }
}
