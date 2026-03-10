package io.github.miguelarmasabt.personal.finances.expenses.categories.service.impl;

import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyRepository;
import io.github.miguelarmasabt.personal.finances.expenses.categories.dto.request.ExpenseCategoryRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.categories.exceptions.ExpenseCategoryNotFoundException;
import io.github.miguelarmasabt.personal.finances.expenses.categories.exceptions.InvalidCategoryIdentityException;
import io.github.miguelarmasabt.personal.finances.expenses.categories.helper.ExpenseCategoryMonthlyTotalResolver;
import io.github.miguelarmasabt.personal.finances.expenses.categories.mapper.ExpenseCategoryMapper;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.ExpenseCategoryRepository;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.entity.ExpenseCategoryEntity;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseRepository;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.aggregation.MonthlyCategoryTotalAggregation;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryResponse;
import io.quarkus.mongodb.panache.common.reactive.Panache;
import io.smallrye.mutiny.Uni;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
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
    var totals = new MonthlyCategoryTotalAggregation(List.of());
    when(mock.categories.findAllForOwner(OWNER_ID)).thenReturn(Uni.createFrom().item(List.of(category)));
    when(mock.expenses.getCurrentMonthTotalsByCategory(OWNER_ID)).thenReturn(Uni.createFrom().item(totals));
    when(mock.monthlyTotals.resolveTotalsInCategoryCurrencies(any(), eq(totals)))
        .thenReturn(Uni.createFrom().item(Map.of(CATEGORY_ID.toHexString(), new BigDecimal("25.50"))));

    // Act
    List<ExpenseCategoryResponse> result = mock.service.findAllCategories(OWNER_ID)
        .await().indefinitely();

    // Assert
    assertThat(result).singleElement().satisfies(response -> {
      assertThat(response.getId()).isEqualTo(CATEGORY_ID.toHexString());
      assertThat(response.getCurrency().getCode()).isEqualTo("PEN");
      assertThat(response.getLimit().getBalance()).isEqualTo("-15.50");
      assertThat(response.getLimit().getIsExceeded()).isTrue();
    });
  }

  @Test
  @DisplayName("Creates one owned category and returns the ObjectId assigned during persistence")
  void givenNewCategory_WhenCreating_ThenReturnPersistedObjectId() {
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
    ExpenseCategoryResponse response = mock.service.createCategory(OWNER_ID, request("Cafe\u0301"))
        .await().indefinitely();

    // Assert
    ArgumentCaptor<ExpenseCategoryEntity> saved = ArgumentCaptor.captor();
    verify(mock.categories).persist(saved.capture());
    assertThat(saved.getValue().getOwnerId()).isEqualTo(OWNER_ID);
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
  @ValueSource(booleans = {true, false})
  @DisplayName("Keeps identity during a rename and updates expense snapshots only when requested")
  void givenOwnedCategory_WhenRenaming_ThenKeepIdAndRespectSnapshotChoice(boolean renameSnapshots) {
    // Arrange
    Mock mock = new Mock();
    ExpenseCategoryEntity existing = category();
    var totals = new MonthlyCategoryTotalAggregation(List.of());
    when(mock.categories.findForOwner(OWNER_ID, CATEGORY_ID)).thenReturn(Uni.createFrom().item(existing));
    when(mock.categories.nameExistsForOwner(OWNER_ID, "LUNCH")).thenReturn(Uni.createFrom().item(false));
    when(mock.categories.updateForOwner(any()))
        .thenAnswer(invocation -> Uni.createFrom().item(invocation.<ExpenseCategoryEntity>getArgument(0)));
    if (renameSnapshots) {
      when(mock.expenses.renameCategory(OWNER_ID, CATEGORY_ID.toHexString(), "LUNCH"))
          .thenReturn(Uni.createFrom().item(1L));
    }
    when(mock.expenses.getCurrentMonthTotalsByCategory(OWNER_ID)).thenReturn(Uni.createFrom().item(totals));
    when(mock.monthlyTotals.resolveTotalsInCategoryCurrencies(any(), eq(totals)))
        .thenReturn(Uni.createFrom().item(Map.of(CATEGORY_ID.toHexString(), BigDecimal.ONE)));

    try (MockedStatic<Panache> transaction = Mockito.mockStatic(Panache.class)) {
      transaction.when(() -> Panache.withTransaction(Mockito.<Supplier<Uni<ExpenseCategoryResponse>>>any()))
          .thenAnswer(invocation -> invocation.<Supplier<Uni<ExpenseCategoryResponse>>>getArgument(0).get());

      // Act
      ExpenseCategoryResponse response = mock.service
          .updateCategory(OWNER_ID, CATEGORY_ID.toHexString(), request("Lunch"), renameSnapshots).await().indefinitely();

      // Assert
      ArgumentCaptor<ExpenseCategoryEntity> saved = ArgumentCaptor.captor();
      verify(mock.categories).updateForOwner(saved.capture());
      assertThat(saved.getValue().getId()).isEqualTo(CATEGORY_ID);
      assertThat(saved.getValue().getOwnerId()).isEqualTo(OWNER_ID);
      assertThat(saved.getValue().getRecipientPatterns()).hasSize(1);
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

  private static ExpenseCategoryEntity category() {
    return new ExpenseCategoryEntity(CATEGORY_ID, OWNER_ID, "FOOD", BigDecimal.TEN,
        List.of(new ExpenseCategoryEntity.RecipientPattern("CONTAINS", "Market")), null, "PEN");
  }

  private static ExpenseCategoryRequestDto request(String name) {
    return new ExpenseCategoryRequestDto(name, BigDecimal.TEN, null, null, null);
  }

  private static final class Mock {

    final ExpenseCategoryRepository categories = Mockito.mock(ExpenseCategoryRepository.class);
    final ExpenseRepository expenses = Mockito.mock(ExpenseRepository.class);
    final ExpenseCategoryMonthlyTotalResolver monthlyTotals = Mockito.mock(ExpenseCategoryMonthlyTotalResolver.class);
    final ExpenseCategoryServiceImpl service;

    Mock() {
      CurrencyRepository currencies = Mockito.mock(CurrencyRepository.class);
      CurrencyEntity pen = new CurrencyEntity();
      pen.setCode("PEN");
      pen.setSymbol("S/");
      pen.setDecimalPrecision(2);
      when(currencies.findEnabled()).thenReturn(Uni.createFrom().item(List.of(pen)));
      when(currencies.defaultCurrencyFrom(List.of(pen))).thenReturn(pen);
      service = new ExpenseCategoryServiceImpl(categories, Mappers.getMapper(ExpenseCategoryMapper.class),
          expenses, monthlyTotals, currencies);
    }
  }
}
