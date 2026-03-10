package io.github.miguelarmasabt.personal.finances.expenses.categories.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.miguelarmasabt.personal.finances.settings.UserPreferencesService;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyRepository;
import io.github.miguelarmasabt.personal.finances.expenses.ExpenseRestMapper;
import io.github.miguelarmasabt.personal.finances.expenses.categories.dto.request.ExpenseCategoryRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.categories.exceptions.ExpenseCategoryNotFoundException;
import io.github.miguelarmasabt.personal.finances.expenses.categories.exceptions.InvalidCategoryIdentityException;
import io.github.miguelarmasabt.personal.finances.expenses.categories.helper.ExpenseCategoryTotalResolver;
import io.github.miguelarmasabt.personal.finances.expenses.categories.mapper.ExpenseCategoryMapper;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.CategoryBudgetPeriod;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.CategoryIcon;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.ExpenseCategoryRepository;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.entity.ExpenseCategoryEntity;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseRepository;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.aggregation.CategoryTotalAggregation;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryCreate;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryResponse;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryUpdate;
import io.quarkus.mongodb.panache.common.reactive.Panache;
import io.smallrye.mutiny.Uni;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ExpenseCategoryServiceImplTest {

  private static final String OWNER_ID = "647b07c9cf964812689bc530";
  private static final ObjectId CATEGORY_ID = new ObjectId("647b07c9cf964812689bc531");

  @Test
  @DisplayName("Lists categories with their own currencies and calculates the balance by ObjectId")
  void givenOwnedCategories_WhenListing_ThenResolveMonthlyBalanceByObjectId() {
    // Arrange
    Mock mock = new Mock();
    ExpenseCategoryEntity category = category();
    category.setIconStyle(null);
    CategoryTotalAggregation totals = new CategoryTotalAggregation(List.of());
    when(mock.categories.findAllForOwner(OWNER_ID)).thenReturn(Uni.createFrom().item(List.of(category)));
    when(mock.expenses.getTotalsByCategory(eq(OWNER_ID), eq(Set.of(CATEGORY_ID.toHexString())), any(), any())).thenReturn(Uni.createFrom().item(totals));
    when(mock.categoryTotals.resolveTotalsInCategoryCurrencies(any(), eq(totals)))
        .thenReturn(Uni.createFrom().item(Map.of(CATEGORY_ID.toHexString(), new BigDecimal("25.50"))));

    // Act
    List<ExpenseCategoryResponse> result = mock.service.findAllCategories(OWNER_ID)
        .await().indefinitely();

    // Assert
    assertThat(result).singleElement().satisfies(response -> {
      assertThat(response.getId()).isEqualTo(CATEGORY_ID.toHexString());
      assertThat(response.getCurrency().getCode()).isEqualTo("PEN");
      assertThat(response.getIcon()).isNull();
      assertThat(response.getBudgetPeriod().toString()).isEqualTo("MONTHLY");
      assertThat(response.getBudgetStart()).isNotNull();
      assertThat(response.getBudgetEndExclusive()).isNotNull();
      assertThat(response.getLimit().getBalance()).isEqualTo("-15.50");
      assertThat(response.getLimit().getIsExceeded()).isTrue();
    });
  }

  @Test
  @DisplayName("Lists mixed categories in their original order and resolves each category using its own period")
  void givenMixedPeriods_WhenListing_ThenResolveOnlyTheOwnBudgetWindow() {
    // Arrange
    Mock mock = new Mock();
    ExpenseCategoryEntity monthly = category();
    ExpenseCategoryEntity annual = category();
    annual.setId(new ObjectId("647b07c9cf964812689bc533"));
    annual.setName("VIAJES");
    annual.setBudgetPeriod(CategoryBudgetPeriod.ANNUAL);
    String monthlyId = monthly.getId().toHexString();
    String annualId = annual.getId().toHexString();
    CategoryTotalAggregation monthTotals = new CategoryTotalAggregation(List.of());
    CategoryTotalAggregation yearTotals = new CategoryTotalAggregation(List.of());
    when(mock.categories.findAllForOwner(OWNER_ID)).thenReturn(Uni.createFrom().item(List.of(annual, monthly)));
    when(mock.expenses.getTotalsByCategory(eq(OWNER_ID), eq(Set.of(monthlyId)), any(), any()))
        .thenReturn(Uni.createFrom().item(monthTotals));
    when(mock.expenses.getTotalsByCategory(eq(OWNER_ID), eq(Set.of(annualId)), any(), any()))
        .thenReturn(Uni.createFrom().item(yearTotals));
    when(mock.categoryTotals.resolveTotalsInCategoryCurrencies(any(), Mockito.same(monthTotals)))
        .thenReturn(Uni.createFrom().item(Map.of(monthlyId, new BigDecimal("3"))));
    when(mock.categoryTotals.resolveTotalsInCategoryCurrencies(any(), Mockito.same(yearTotals)))
        .thenReturn(Uni.createFrom().item(Map.of(annualId, new BigDecimal("11"))));

    // Act
    List<ExpenseCategoryResponse> result = mock.service.findAllCategories(OWNER_ID).await().indefinitely();

    // Assert
    assertThat(result).extracting(ExpenseCategoryResponse::getId).containsExactly(annualId, monthlyId);
    assertThat(result).extracting(response -> response.getLimit().getBalance()).containsExactly("-1", "7");
    assertThat(result.getFirst().getBudgetStart().toString()).endsWith("-01-01");
    assertThat(result.getFirst().getBudgetEndExclusive().toString()).endsWith("-01-01");
    assertQueriedWindow(mock.expenses, monthlyId, result.getLast());
    assertQueriedWindow(mock.expenses, annualId, result.getFirst());
    Mockito.verifyNoMoreInteractions(mock.expenses);
  }

  @ParameterizedTest
  @CsvSource(value = {"|MONTHLY", "ANNUAL|ANNUAL"}, delimiter = '|')
  @DisplayName("Creates a category with the selected period or the monthly default")
  void givenNewCategory_WhenCreating_ThenReturnPersistedObjectIdAndPeriod(
      CategoryBudgetPeriod requestedPeriod, CategoryBudgetPeriod expectedPeriod) {
    // Arrange
    Mock mock = new Mock();
    when(mock.categories.nameExistsForOwner(OWNER_ID, "CAF\u00c9")).thenReturn(Uni.createFrom().item(false));
    when(mock.categories.persist(any(ExpenseCategoryEntity.class))).thenAnswer(invocation -> {
      ExpenseCategoryEntity candidate = invocation.getArgument(0);
      assertThat(candidate.getId()).isNull();
      candidate.setId(CATEGORY_ID);
      return Uni.createFrom().item(candidate);
    });

    // Act
    ExpenseCategoryRequestDto request = request("Cafe\u0301");
    request.setIcon(new CategoryIcon("food", "TEAL"));
    request.setBudgetPeriod(requestedPeriod);
    ExpenseCategoryResponse response = mock.service.createCategory(OWNER_ID, request)
        .await().indefinitely();

    // Assert
    ArgumentCaptor<ExpenseCategoryEntity> saved = ArgumentCaptor.captor();
    verify(mock.categories).persist(saved.capture());
    assertThat(saved.getValue().getOwnerId()).isEqualTo(OWNER_ID);
    assertThat(saved.getValue().getIconStyle().getName()).isEqualTo("food");
    assertThat(saved.getValue().getIconStyle().getColor()).isEqualTo("TEAL");
    assertThat(saved.getValue().getBudgetPeriod()).isEqualTo(expectedPeriod);
    assertThat(response.getBudgetPeriod().toString()).isEqualTo(expectedPeriod.name());
    assertThat(response.getBudgetStart()).isNotNull();
    assertThat(response.getBudgetEndExclusive()).isNotNull();
    assertThat(response.getIcon().getName()).isEqualTo("food");
    assertThat(response.getIcon().getColor()).isEqualTo("TEAL");
    assertThat(response.getId()).isEqualTo(CATEGORY_ID.toHexString());
    assertThat(response.getName()).isEqualTo("CAF\u00c9");
    assertThat(response.getLimit().getBalance()).isEqualTo("10");
  }

  @Test
  @DisplayName("Rejects a canonical duplicate before inserting a category")
  void givenSameCanonicalName_WhenCreating_ThenRejectDuplicate() {
    // Arrange
    Mock mock = new Mock();
    when(mock.categories.nameExistsForOwner(OWNER_ID, "CAF\u00c9")).thenReturn(Uni.createFrom().item(true));

    // Act / Assert
    assertThatThrownBy(() -> mock.service.createCategory(OWNER_ID, request("Cafe\u0301")).await().indefinitely())
        .isInstanceOf(InvalidCategoryIdentityException.class);
    verify(mock.categories, never()).persist(any(ExpenseCategoryEntity.class));
  }

  @ParameterizedTest
  @CsvSource(value = {"true||food|ANNUAL||ANNUAL", "false||food||ANNUAL|ANNUAL",
      "false|transport|transport|ANNUAL|MONTHLY|MONTHLY", "false|''||||MONTHLY"}, delimiter = '|')
  @DisplayName("Keeps category identity and applies icon and expense snapshot changes")
  void givenOwnedCategory_WhenRenaming_ThenKeepIdAndApplyChanges(
      boolean renameSnapshots, String requestedIcon, String expectedIcon, CategoryBudgetPeriod savedPeriod,
      CategoryBudgetPeriod requestedPeriod, CategoryBudgetPeriod expectedPeriod) {
    // Arrange
    Mock mock = new Mock();
    ExpenseCategoryEntity existing = category();
    existing.setBudgetPeriod(savedPeriod);
    CategoryTotalAggregation totals = new CategoryTotalAggregation(List.of());
    when(mock.categories.findForOwner(OWNER_ID, CATEGORY_ID)).thenReturn(Uni.createFrom().item(existing));
    when(mock.categories.nameExistsForOwner(OWNER_ID, "LUNCH")).thenReturn(Uni.createFrom().item(false));
    when(mock.categories.updateForOwner(any()))
        .thenAnswer(invocation -> Uni.createFrom().item(invocation.<ExpenseCategoryEntity>getArgument(0)));
    if (renameSnapshots) {
      when(mock.expenses.renameCategory(OWNER_ID, CATEGORY_ID.toHexString(), "LUNCH"))
          .thenReturn(Uni.createFrom().item(1L));
    }
    when(mock.expenses.getTotalsByCategory(eq(OWNER_ID), eq(Set.of(CATEGORY_ID.toHexString())), any(), any())).thenReturn(Uni.createFrom().item(totals));
    when(mock.categoryTotals.resolveTotalsInCategoryCurrencies(any(), eq(totals)))
        .thenReturn(Uni.createFrom().item(Map.of(CATEGORY_ID.toHexString(), BigDecimal.ONE)));

    try (MockedStatic<Panache> transaction = Mockito.mockStatic(Panache.class)) {
      transaction.when(() -> Panache.withTransaction(Mockito.<Supplier<Uni<ExpenseCategoryResponse>>>any()))
          .thenAnswer(invocation -> invocation.<Supplier<Uni<ExpenseCategoryResponse>>>getArgument(0).get());

      // Act
      ExpenseCategoryRequestDto request = request("Lunch");
      if (requestedIcon != null) {
        request.setIcon(new CategoryIcon(requestedIcon.isEmpty() ? null : requestedIcon, null));
      }
      request.setBudgetPeriod(requestedPeriod);
      ExpenseCategoryResponse response = mock.service
          .updateCategory(OWNER_ID, CATEGORY_ID.toHexString(), request, renameSnapshots).await().indefinitely();

      // Assert
      ArgumentCaptor<ExpenseCategoryEntity> saved = ArgumentCaptor.captor();
      verify(mock.categories).updateForOwner(saved.capture());
      assertThat(saved.getValue().getId()).isEqualTo(CATEGORY_ID);
      assertThat(saved.getValue().getOwnerId()).isEqualTo(OWNER_ID);
      assertThat(saved.getValue().getRecipientPatterns()).hasSize(1);
      if (expectedIcon == null) {
        assertThat(saved.getValue().getIconStyle()).isNull();
        assertThat(response.getIcon()).isNull();
      } else {
        assertThat(saved.getValue().getIconStyle().getName()).isEqualTo(expectedIcon);
        assertThat(response.getIcon().getName()).isEqualTo(expectedIcon);
      }
      assertThat(response.getBudgetPeriod().toString()).isEqualTo(expectedPeriod.name());
      if (savedPeriod != null || requestedPeriod != null) {
        assertThat(saved.getValue().getBudgetPeriod()).isEqualTo(expectedPeriod);
      }
      assertThat(response.getId()).isEqualTo(CATEGORY_ID.toHexString());
      assertThat(response.getLimit().getBalance()).isEqualTo("9");
      verify(mock.expenses, Mockito.times(renameSnapshots ? 1 : 0))
          .renameCategory(OWNER_ID, CATEGORY_ID.toHexString(), "LUNCH");
    }
  }

  @Test
  @DisplayName("An ID outside the owner's catalog cannot be deleted")
  void givenCategoryOutsideOwner_WhenDeleting_ThenReturnNotFound() {
    // Arrange
    Mock mock = new Mock();
    when(mock.categories.deleteForOwner(OWNER_ID, CATEGORY_ID))
        .thenReturn(Uni.createFrom().failure(new ExpenseCategoryNotFoundException(CATEGORY_ID.toHexString())));

    // Act / Assert
    assertThatThrownBy(() -> mock.service.deleteCategory(OWNER_ID, CATEGORY_ID.toHexString()).await().indefinitely())
        .isInstanceOf(ExpenseCategoryNotFoundException.class);
    verifyNoInteractions(mock.expenses);
  }

  @Test
  @DisplayName("Maps explicit annual periods and preserves an omitted period on edits")
  void givenCategoryJson_WhenMappingRequests_ThenPreserveExplicitAndOmittedPeriod() throws JsonProcessingException {
    // Arrange
    ObjectMapper json = new ObjectMapper();
    ExpenseRestMapper mapper = Mappers.getMapper(ExpenseRestMapper.class);
    ExpenseCategoryCreate create = json.readValue(
        "{\"name\":\"VIAJES\",\"limit\":\"1200\",\"budgetPeriod\":\"ANNUAL\"}", ExpenseCategoryCreate.class);
    ExpenseCategoryUpdate updateWithoutPeriod = json.readValue(
        "{\"name\":\"VIAJES\",\"limit\":\"1200\"}", ExpenseCategoryUpdate.class);

    // Act
    ExpenseCategoryRequestDto annual = mapper.toCategory(create);
    ExpenseCategoryRequestDto omitted = mapper.toCategory(updateWithoutPeriod);

    // Assert
    assertThat(annual.getBudgetPeriod()).isEqualTo(CategoryBudgetPeriod.ANNUAL);
    assertThat(omitted.getBudgetPeriod()).isNull();
    assertThatThrownBy(() -> json.readValue("{\"budgetPeriod\":\"WEEKLY\"}", ExpenseCategoryCreate.class))
        .isInstanceOf(JsonProcessingException.class);
  }

  private static void assertQueriedWindow(ExpenseRepository repository, String id, ExpenseCategoryResponse response) {
    LocalDate start = LocalDate.parse(response.getBudgetStart());
    LocalDate endExclusive = LocalDate.parse(response.getBudgetEndExclusive());
    verify(repository).getTotalsByCategory(OWNER_ID, Set.of(id),
        start.atStartOfDay(ZoneId.of("America/Lima")).toInstant(),
        endExclusive.atStartOfDay(ZoneId.of("America/Lima")).toInstant());
  }

  private static ExpenseCategoryEntity category() {
    return new ExpenseCategoryEntity(CATEGORY_ID, OWNER_ID, "FOOD", BigDecimal.TEN,
        List.of(new ExpenseCategoryEntity.RecipientPattern("CONTAINS", "Market")), null, "PEN", new CategoryIcon("food", null), null);
  }

  private static ExpenseCategoryRequestDto request(String name) {
    return new ExpenseCategoryRequestDto(name, BigDecimal.TEN, null, null, null, null, null);
  }

  private static final class Mock {

    final ExpenseCategoryRepository categories = Mockito.mock(ExpenseCategoryRepository.class);
    final ExpenseRepository expenses = Mockito.mock(ExpenseRepository.class);
    final ExpenseCategoryTotalResolver categoryTotals = Mockito.mock(ExpenseCategoryTotalResolver.class);
    final ExpenseCategoryServiceImpl service;

    Mock() {
      CurrencyRepository currencies = Mockito.mock(CurrencyRepository.class);
      CurrencyEntity pen = new CurrencyEntity();
      pen.setCode("PEN");
      pen.setSymbol("S/");
      pen.setDecimalPrecision(2);
      when(currencies.findEnabled()).thenReturn(Uni.createFrom().item(List.of(pen)));
      when(currencies.defaultCurrencyFrom(List.of(pen))).thenReturn(pen);
      UserPreferencesService preferences = Mockito.mock(UserPreferencesService.class);
      when(preferences.timeZone(OWNER_ID)).thenReturn(Uni.createFrom().item(ZoneId.of("America/Lima")));
      service = new ExpenseCategoryServiceImpl(categories, Mappers.getMapper(ExpenseCategoryMapper.class),
          expenses, categoryTotals, currencies, preferences);
    }
  }
}
