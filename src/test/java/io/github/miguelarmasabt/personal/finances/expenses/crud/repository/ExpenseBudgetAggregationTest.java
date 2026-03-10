package io.github.miguelarmasabt.personal.finances.expenses.crud.repository;

import com.mongodb.client.model.Filters;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.CategoryBudgetPeriod;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.CategoryBudgetWindow;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.aggregation.CategoryTotalAggregation;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.entity.ExpenseEntity;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@QuarkusTest
class ExpenseBudgetAggregationTest {

  @Inject
  ExpenseRepository repository;

  @Test
  @DisplayName("MongoDB sums category spending inside each Lima period by owner and currency")
  void givenDatedExpenses_WhenAggregatingBudgets_ThenEnforceWindowOwnerAndCategory() {
    // Arrange
    String owner = new ObjectId().toHexString();
    String otherOwner = new ObjectId().toHexString();
    String category = new ObjectId().toHexString();
    String otherCategory = new ObjectId().toHexString();
    LocalDate today = LocalDate.of(2027, 3, 15);
    CategoryBudgetWindow month = CategoryBudgetWindow.current(CategoryBudgetPeriod.MONTHLY, today);
    CategoryBudgetWindow year = CategoryBudgetWindow.current(CategoryBudgetPeriod.ANNUAL, today);
    List<ExpenseEntity> expenses = List.of(
        expense(owner, category, year.startInstant().minusMillis(1), "PEN", "1000"),
        expense(owner, category, year.startInstant(), "PEN", "100"),
        expense(owner, category, month.startInstant().minusMillis(1), "PEN", "10"),
        expense(owner, category, month.startInstant(), "PEN", "30.25"),
        expense(owner, category, month.endExclusiveInstant().minusMillis(1), "USD", "4.50"),
        expense(owner, category, month.endExclusiveInstant(), "PEN", "40"),
        expense(owner, category, year.endExclusiveInstant(), "PEN", "1000"),
        expense(owner, category, null, "PEN", "1000"),
        expense(owner, otherCategory, month.startInstant(), "PEN", "1000"),
        expense(otherOwner, category, month.startInstant(), "PEN", "1000"));

    try {
      repository.persist(expenses).await().indefinitely();

      // Act
      CategoryTotalAggregation monthlyTotals = repository.getTotalsByCategory(owner, Set.of(category),
          month.startInstant(), month.endExclusiveInstant()).await().indefinitely();
      CategoryTotalAggregation annualTotals = repository.getTotalsByCategory(owner, Set.of(category),
          year.startInstant(), year.endExclusiveInstant()).await().indefinitely();

      // Assert
      assertThat(monthlyTotals.getCategories()).singleElement().satisfies(result -> {
        assertThat(result.getCategoryId()).isEqualTo(category);
        assertThat(totalsByCurrency(result)).containsExactlyInAnyOrderEntriesOf(Map.of(
            "PEN", new BigDecimal("30.25"), "USD", new BigDecimal("4.50")));
      });
      assertThat(annualTotals.getCategories()).singleElement().satisfies(result -> {
        assertThat(result.getCategoryId()).isEqualTo(category);
        assertThat(totalsByCurrency(result)).containsExactlyInAnyOrderEntriesOf(Map.of(
            "PEN", new BigDecimal("180.25"), "USD", new BigDecimal("4.50")));
      });
    } finally {
      repository.delete(Filters.in("ownerId", owner, otherOwner)).await().indefinitely();
    }
  }

  private static ExpenseEntity expense(String owner, String category, Instant date, String currency, String amount) {
    return new ExpenseEntity(new ObjectId(), owner, null, date,
        new ExpenseEntity.ExpenseDetail("PRUEBA", category, null, null, null), currency, new BigDecimal(amount));
  }

  private static Map<String, BigDecimal> totalsByCurrency(CategoryTotalAggregation.ExpenseCategory category) {
    return category.getTotalsByCurrency().stream().collect(Collectors.toMap(
        CategoryTotalAggregation.CurrencyTotal::getCurrency, CategoryTotalAggregation.CurrencyTotal::getTotal));
  }
}
