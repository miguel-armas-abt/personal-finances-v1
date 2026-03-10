package io.github.miguelarmasabt.personal.finances.expenses.crud.repository;

import io.github.miguelarmasabt.personal.finances.commons.movements.exceptions.MovementNotFoundException;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.CursorEncoder;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.MovementRepository;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.MovementSnapshot;
import io.github.miguelarmasabt.personal.finances.commons.movements.sync.repository.MongoGmailMovementStore;
import com.mongodb.client.MongoClient;
import com.mongodb.client.model.Filters;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.CategoryBudgetPeriod;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.CategoryBudgetWindow;
import io.github.miguelarmasabt.personal.finances.commons.movements.model.LoanMovement;
import io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionDirection;
import io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionScope;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.aggregation.CategoryTotalAggregation;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.aggregation.DailyMovementTotalsAggregation;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.criteria.MovementSearchCriteria;
import io.github.miguelarmasabt.personal.finances.commons.movements.exceptions.TransactionConflictException;
import io.github.miguelarmasabt.personal.finances.incomes.exceptions.IncomeNotFoundException;
import io.github.miguelarmasabt.personal.finances.incomes.repository.IncomeEntity;
import io.github.miguelarmasabt.personal.finances.incomes.repository.IncomeRepository;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.LoanMovementStore;
import io.github.miguelarmasabt.personal.finances.loans.model.LoanSide;
import io.github.miguelarmasabt.personal.finances.loans.repository.LoanEntity;
import io.github.miguelarmasabt.personal.finances.loans.repository.LoanRepository;
import io.github.miguelarmasabt.personal.finances.loans.service.LoanService;
import io.quarkus.mongodb.panache.common.reactive.Panache;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.vertx.core.runtime.context.VertxContextSafetyToggle;
import io.smallrye.common.vertx.VertxContext;
import io.smallrye.mutiny.Uni;
import io.vertx.core.Vertx;
import jakarta.inject.Inject;
import org.bson.types.ObjectId;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@QuarkusTest
class ExpenseBudgetAggregationTest {

  @Inject
  MovementRepository repository;

  @Inject
  ExpenseRepository expenses;

  @Inject
  IncomeRepository incomes;

  @Inject
  MongoGmailMovementStore gmail;

  @Inject
  LoanMovementStore loanMovements;

  @Inject
  LoanRepository loans;

  @Inject
  LoanService loanService;

  @Inject
  MongoClient mongo;

  @Inject
  Vertx vertx;

  @ConfigProperty(name = "quarkus.mongodb.database")
  String database;

  @Test
  @DisplayName("MongoDB sums category spending inside each Lima period by owner and currency")
  void givenDatedExpenses_WhenAggregatingBudgets_ThenEnforceWindowOwnerAndCategory() {
    // Arrange
    String owner = new ObjectId().toHexString();
    String otherOwner = new ObjectId().toHexString();
    String category = new ObjectId().toHexString();
    String otherCategory = new ObjectId().toHexString();
    LocalDate today = LocalDate.of(2027, 3, 15);
    CategoryBudgetWindow month = CategoryBudgetWindow.current(CategoryBudgetPeriod.MONTHLY, today, java.time.ZoneId.of("America/Lima"));
    CategoryBudgetWindow year = CategoryBudgetWindow.current(CategoryBudgetPeriod.ANNUAL, today, java.time.ZoneId.of("America/Lima"));
    List<ExpenseEntity> fixtures = List.of(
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
      expenses.persist(fixtures).await().indefinitely();

      // Act
      CategoryTotalAggregation monthlyTotals = expenses.getTotalsByCategory(owner, Set.of(category),
          month.startInstant(), month.endExclusiveInstant()).await().indefinitely();
      CategoryTotalAggregation annualTotals = expenses.getTotalsByCategory(owner, Set.of(category),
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
      deleteFixtures(owner, otherOwner);
    }
  }

  @Test
  @DisplayName("The calendar includes actual cash movements while budgets ignore income and loan transactions")
  void givenIncomeLoanAndExpense_whenQuerying_thenKeepDirectionAndBudgetScope() {
    String owner = new ObjectId().toHexString();
    String category = new ObjectId().toHexString();
    Instant date = Instant.parse("2026-12-25T12:00:00Z");
    Instant from = date.minusSeconds(10);
    Instant to = date.plusSeconds(10);
    ExpenseEntity regular = expense(owner, category, date, "PEN", "50");
    IncomeEntity income = income(owner, date, "1200");
    ExpenseEntity loan = expense(owner, category, date, "PEN", "100");
    loan.setLoanId(new ObjectId().toHexString());
    loan.setLoanMovement(LoanMovement.PRINCIPAL);

    try {
      expenses.persist(List.of(regular, loan)).await().indefinitely();
      incomes.persist(income).await().indefinitely();
      MovementSearchCriteria criteria = new MovementSearchCriteria();
      criteria.setOwnerId(owner);
      assertThat(repository.search(criteria).collect().asList().await().indefinitely())
          .extracting(MovementSnapshot::getId).containsExactlyInAnyOrder(regular.getId(), loan.getId());
      criteria.setDirection(TransactionScope.ALL);
      assertThat(repository.search(criteria).collect().asList().await().indefinitely())
          .extracting(MovementSnapshot::getId).containsExactlyInAnyOrder(regular.getId(), income.getId(), loan.getId());
      List<ObjectId> sorted = java.util.stream.Stream.of(regular.getId(), income.getId(), loan.getId())
          .sorted(Comparator.reverseOrder()).toList();
      var firstPage = repository.searchBySortPagination(criteria, 2, null).collect().asList().await().indefinitely();
      assertThat(firstPage.stream().limit(2).map(MovementSnapshot::getId)).containsExactlyElementsOf(sorted.subList(0, 2));
      var nextPage = repository.searchBySortPagination(criteria, 2, new CursorEncoder.Cursor(date, sorted.get(1)))
          .collect().asList().await().indefinitely();
      assertThat(nextPage).extracting(MovementSnapshot::getId).containsExactly(sorted.get(2));
      criteria.setDirection(TransactionScope.INCOME);
      assertThat(repository.search(criteria).collect().asList().await().indefinitely())
          .singleElement().extracting(MovementSnapshot::getId).isEqualTo(income.getId());

      var categoryTotals = expenses.getTotalsByCategory(owner, Set.of(category), from, to).await().indefinitely();
      assertThat(categoryTotals.getCategories()).singleElement()
          .satisfies(value -> assertThat(totalsByCurrency(value)).containsOnlyKeys("PEN")
              .satisfies(totals -> assertThat(totals.get("PEN")).isEqualByComparingTo("50")));

      var spent = repository.getDailyTotals(owner, from, to, List.of("PEN"), ZoneOffset.UTC,
          TransactionDirection.EXPENSE).await().indefinitely();
      var received = repository.getDailyTotals(owner, from, to, List.of("PEN"), ZoneOffset.UTC,
          TransactionDirection.INCOME).await().indefinitely();
      assertThat(dailyTotal(spent)).isEqualByComparingTo("150");
      assertThat(dailyTotal(received)).isEqualByComparingTo("1200");
    } finally {
      deleteFixtures(owner);
    }
  }

  @Test
  @DisplayName("Movement writes enforce the owner, direction and loan link in MongoDB")
  void givenOwnedAndLinkedMovements_WhenWriting_ThenOnlyMatchingUnlinkedRowsAreWritable() {
    // Arrange
    String owner = new ObjectId().toHexString();
    String otherOwner = new ObjectId().toHexString();
    Instant date = Instant.parse("2026-12-25T12:00:00Z");
    IncomeEntity income = income(owner, date, "20");
    IncomeEntity linked = income(owner, date, "10");
    linked.setLoanId(new ObjectId().toHexString());
    ExpenseEntity expensePatch = expense(owner, null, null, "PEN", "2");

    try {
      incomes.persist(List.of(income, linked)).await().indefinitely();

      // Act and assert
      String incomeId = income.getId().toHexString();
      assertThatThrownBy(() -> expenses.updateById(incomeId, expensePatch).await().indefinitely())
          .isInstanceOf(MovementNotFoundException.class);
      assertThatThrownBy(() -> expenses.deleteByIdForUser(owner, incomeId).await().indefinitely())
          .isInstanceOf(MovementNotFoundException.class);
      assertThatThrownBy(() -> incomes.delete(otherOwner, incomeId).await().indefinitely())
          .isInstanceOf(IncomeNotFoundException.class);
      assertThatThrownBy(() -> incomes.delete(owner, linked.getId().toHexString()).await().indefinitely())
          .isInstanceOf(TransactionConflictException.class);
      assertThat(incomes.findById(income.getId()).await().indefinitely().getAmount()).isEqualByComparingTo("20");
      incomes.delete(owner, incomeId).await().indefinitely();
    } finally {
      deleteFixtures(owner);
    }
  }

  @Test
  @DisplayName("Processing a Gmail message again preserves its original movement and reports no duplicate")
  void givenExistingGmailMovement_whenUpsertingAgain_thenPreserveExistingAndScopeByOwner() {
    String owner = new ObjectId().toHexString();
    String otherOwner = new ObjectId().toHexString();
    Instant date = Instant.parse("2026-12-25T12:00:00Z");
    MovementSnapshot original = movement(owner, date, "100");
    original.setGmailMessageId("same-gmail-id");
    original.setDirection(TransactionDirection.INCOME);
    MovementSnapshot duplicate = movement(owner, date, "300");
    duplicate.setGmailMessageId("same-gmail-id");
    MovementSnapshot other = movement(otherOwner, date, "700");
    other.setGmailMessageId("same-gmail-id");

    try {
      assertThat(importGmail(owner, original).orTimeout(20, TimeUnit.SECONDS).join())
          .containsExactly(original.getGmailMessageId());
      assertThat(importGmail(owner, duplicate).orTimeout(20, TimeUnit.SECONDS).join()).isEmpty();
      assertThat(importGmail(otherOwner, other).orTimeout(20, TimeUnit.SECONDS).join())
          .containsExactly(other.getGmailMessageId());
      assertThat(incomes.list(Filters.eq("ownerId", owner)).await().indefinitely()).singleElement()
          .satisfies(saved -> {
            assertThat(saved.getAmount()).isEqualByComparingTo("100");
            assertThat(saved.getDate()).isEqualTo(date);
          });
      assertThat(expenses.count(Filters.eq("ownerId", owner)).await().indefinitely()).isZero();
      assertThat(expenses.count(Filters.eq("ownerId", otherOwner)).await().indefinitely()).isEqualTo(1);

      incomes.delete(Filters.and(Filters.eq("ownerId", owner), Filters.eq("gmailMessageId", original.getGmailMessageId())))
          .await().indefinitely();
      assertThat(gmail.existsGmailMessages(owner, List.of(original.getGmailMessageId())).await().indefinitely()).isEmpty();
      assertThat(importGmail(owner, original).orTimeout(20, TimeUnit.SECONDS).join())
          .containsExactly(original.getGmailMessageId());
      assertThat(gmail.existsGmailMessages(owner, List.of(original.getGmailMessageId())).await().indefinitely())
          .containsExactly(original.getGmailMessageId());

      original.setId(new ObjectId());
      original.setGmailMessageId("concurrent-gmail-id");
      duplicate.setGmailMessageId("concurrent-gmail-id");
      var first = importGmail(owner, original);
      var second = importGmail(owner, duplicate);
      CompletableFuture.allOf(first, second).orTimeout(20, TimeUnit.SECONDS).join();
      assertThat(java.util.stream.Stream.concat(first.join().stream(), second.join().stream()))
          .containsExactly("concurrent-gmail-id");
      var imported = Filters.and(Filters.eq("ownerId", owner), Filters.eq("gmailMessageId", "concurrent-gmail-id"));
      long importedExpenses = expenses.count(imported).await().indefinitely();
      long importedIncomes = incomes.count(imported).await().indefinitely();
      assertThat(importedExpenses + importedIncomes).isEqualTo(1);
    } finally {
      deleteFixtures(owner, otherOwner);
    }
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  @DisplayName("Loan deletion keeps or removes linked movements and scopes both choices by owner")
  void givenLinkedMovements_WhenDeletingLoan_ThenApplySelectedPolicy(boolean deleteMovements) {
    // Arrange
    String owner = new ObjectId().toHexString();
    String otherOwner = new ObjectId().toHexString();
    ObjectId loanId = new ObjectId();
    Instant date = Instant.parse("2026-12-25T12:00:00Z");
    ExpenseEntity principal = expense(owner, new ObjectId().toHexString(), date, "PEN", "100");
    IncomeEntity payment = income(owner, date, "15");
    payment.setGmailMessageId("loan-payment-receipt");
    payment.getDetail().setRecipient("Transfer [15]");
    IncomeEntity unrelated = income(otherOwner, date, "15");
    unrelated.setLoanId(loanId.toHexString());
    unrelated.setLoanMovement(LoanMovement.PAYMENT);
    LoanEntity loan = new LoanEntity(loanId, owner, LoanSide.RECEIVABLE.name(), "Ada", "PEN",
        new BigDecimal("100"), BigDecimal.ZERO, "2026-12-31", date, null, principal.getId().toHexString(),
        principal.getId().toHexString(), List.of(), null);

    try {
      expenses.persist(principal).await().indefinitely();
      incomes.persist(List.of(payment, unrelated)).await().indefinitely();
      loans.persist(loan).await().indefinitely();

      onContext(() -> Panache.withTransaction(() -> loanMovements.linkLoanMovement(owner, principal.getId(),
          TransactionDirection.EXPENSE, loanId.toHexString(), LoanMovement.PRINCIPAL, "LOAN", "$note [15]")
          .chain(() -> loanMovements.linkLoanMovement(owner, payment.getId(), TransactionDirection.INCOME,
              loanId.toHexString(), LoanMovement.PAYMENT, null, null))));

      MovementSearchCriteria criteria = new MovementSearchCriteria();
      criteria.setOwnerId(owner);
      criteria.setDirection(TransactionScope.ALL);
      criteria.setText("[15]");
      assertThat(repository.searchBySortPagination(criteria, 10, null).collect().asList().await().indefinitely())
          .extracting(MovementSnapshot::getId).containsExactlyInAnyOrder(principal.getId(), payment.getId());

      // Act
      onContext(() -> loanService.delete(owner, loanId.toHexString(), deleteMovements));

      // Assert
      assertThat(loans.findById(loanId).await().indefinitely()).isNull();
      assertThat(incomes.findById(unrelated.getId()).await().indefinitely().getLoanId()).isEqualTo(loanId.toHexString());
      if (deleteMovements) {
        assertThat(expenses.findById(principal.getId()).await().indefinitely()).isNull();
        assertThat(incomes.findById(payment.getId()).await().indefinitely()).isNull();
        MovementSnapshot receipt = movement(owner, date, "15");
        receipt.setDirection(TransactionDirection.INCOME);
        receipt.setGmailMessageId(payment.getGmailMessageId());
        assertThat(importGmail(owner, receipt).orTimeout(20, TimeUnit.SECONDS).join()).isEmpty();
      } else {
        assertThat(expenses.findById(principal.getId()).await().indefinitely()).satisfies(retained -> {
          assertThat(retained.getLoanId()).isNull();
          assertThat(retained.getLoanMovement()).isNull();
          assertThat(retained.getDetail().getCategory()).isEqualTo("PRUEBA");
          assertThat(retained.getDetail().getCategoryId()).isEqualTo(principal.getDetail().getCategoryId());
          assertThat(retained.getDetail().getComments()).isEqualTo("$note [15]");
        });
        assertThat(incomes.findById(payment.getId()).await().indefinitely().getLoanId()).isNull();
      }
    } finally {
      loans.deleteById(loanId).await().indefinitely();
      deleteFixtures(owner, otherOwner);
    }
  }

  private <T> T onContext(Supplier<Uni<T>> operation) {
    CompletableFuture<T> result = new CompletableFuture<>();
    var context = VertxContext.createNewDuplicatedContext(vertx.getOrCreateContext());
    VertxContextSafetyToggle.setContextSafe(context, true);
    context.runOnContext(ignored -> Uni.createFrom().deferred(operation::get)
        .subscribe().with(result::complete, result::completeExceptionally));
    return result.orTimeout(20, TimeUnit.SECONDS).join();
  }

  private static BigDecimal dailyTotal(DailyMovementTotalsAggregation aggregation) {
    return aggregation.getDays().getFirst().getTotalsByCurrency().getFirst().getTotal();
  }

  private CompletableFuture<List<String>> importGmail(String owner, MovementSnapshot receipt) {
    var result = new CompletableFuture<List<String>>();
    var context = VertxContext.createNewDuplicatedContext(vertx.getOrCreateContext());
    VertxContextSafetyToggle.setContextSafe(context, true);
    context.runOnContext(ignored -> Uni.createFrom().deferred(() -> gmail.saveNewGmailMovements(owner, List.of(receipt)))
        .subscribe().with(result::complete, result::completeExceptionally));
    return result;
  }

  private void deleteFixtures(String... owners) {
    var filter = Filters.in("ownerId", owners);
    expenses.delete(filter).await().indefinitely();
    incomes.delete(filter).await().indefinitely();
    mongo.getDatabase(database).getCollection("gmail_movement_imports")
        .deleteMany(Filters.in("_id.ownerId", owners));
  }

  private static ExpenseEntity expense(String owner, String category, Instant date, String currency, String amount) {
    return new ExpenseEntity(new ObjectId(), owner, null, date,
        new ExpenseEntity.Detail("PRUEBA", category, null, null, null), currency, new BigDecimal(amount), null, null);
  }

  private static IncomeEntity income(String owner, Instant date, String amount) {
    return new IncomeEntity(new ObjectId(), owner, null, date,
        new IncomeEntity.Detail(null, null, null), "PEN", new BigDecimal(amount), null, null, null, null);
  }

  private static MovementSnapshot movement(String owner, Instant date, String amount) {
    return new MovementSnapshot(new ObjectId(), owner, null, date, new MovementSnapshot.Detail(null, null, null, null, null),
        "PEN", new BigDecimal(amount));
  }

  private static Map<String, BigDecimal> totalsByCurrency(CategoryTotalAggregation.ExpenseCategory category) {
    return category.getTotalsByCurrency().stream().collect(Collectors.toMap(
        CategoryTotalAggregation.CurrencyTotal::getCurrency, CategoryTotalAggregation.CurrencyTotal::getTotal));
  }
}
