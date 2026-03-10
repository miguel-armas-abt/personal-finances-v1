package io.github.miguelarmasabt.personal.finances.expenses.categories.service.impl;

import io.github.miguelarmasabt.commons.properties.ApplicationProperties;
import io.github.miguelarmasabt.commons.properties.business.BusinessProperties;
import io.github.miguelarmasabt.commons.properties.business.expenses.ExpenseProperties;
import io.github.miguelarmasabt.personal.finances.expenses.categories.dto.request.ExpenseCategoryAssignmentRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.categories.mapper.ExpenseCategoryAssignmentMapper;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.AssignableExpenseCategories;
import io.github.miguelarmasabt.personal.finances.expenses.categories.service.ExpenseCategoryService;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseRepository;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.criteria.MovementSearchCriteria;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseEntity;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryRecipientPatternResponse;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryResponse;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseUpdatedResponseDto;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ExpenseCategoryAssignmentServiceImplTest {

  @ParameterizedTest
  @ValueSource(ints = {30, 120})
  @DisplayName("Given a configured lookback, when assigning categories, then search within that period")
  void givenConfiguredLookback_WhenAssignCategories_ThenSearchWithinThatPeriod(int days) {
    ExpenseRepository repository = mock(ExpenseRepository.class);
    ExpenseCategoryService categoryService = mock(ExpenseCategoryService.class);
    ApplicationProperties properties = assignmentProperties(days);
    String ownerId = "owner-id";
    when(categoryService.findAllAssignableCategories(ownerId))
        .thenReturn(Uni.createFrom().item(new AssignableExpenseCategories("PEN", List.of(), java.time.ZoneId.of("America/Lima"))));
    when(repository.search(any(MovementSearchCriteria.class))).thenReturn(Multi.createFrom().empty());
    ExpenseCategoryAssignmentServiceImpl service = new ExpenseCategoryAssignmentServiceImpl(
        repository, categoryService, Mappers.getMapper(ExpenseCategoryAssignmentMapper.class), properties);

    Instant earliest = Instant.now().minus(days, ChronoUnit.DAYS);
    service.assignCategories(ownerId, new ExpenseCategoryAssignmentRequestDto(false)).await().indefinitely();
    Instant latest = Instant.now().minus(days, ChronoUnit.DAYS);

    ArgumentCaptor<MovementSearchCriteria> criteria = ArgumentCaptor.forClass(MovementSearchCriteria.class);
    verify(repository).search(criteria.capture());
    assertThat(criteria.getValue().getOwnerId()).isEqualTo(ownerId);
    assertThat(criteria.getValue().getFrom()).isAfterOrEqualTo(earliest).isBeforeOrEqualTo(latest);
  }

  @ParameterizedTest
  @ValueSource(longs = {0L, 1L})
  @DisplayName("Given a matched rule, when reassigning an expense, then patch only its category and count the update")
  void givenMatchingRule_WhenReassignExpense_ThenPatchOnlyCategory(long updated) {
    // Arrange
    String ownerId = "owner-id";
    ObjectId expenseId = new ObjectId("507f1f77bcf86cd799439011");
    String categoryId = "507f1f77bcf86cd799439012";
    ExpenseEntity expense = new ExpenseEntity();
    expense.setId(expenseId);
    expense.setOwnerId(ownerId);
    expense.setDetail(new ExpenseEntity.Detail("VIAJES", "507f1f77bcf86cd799439013", "Nota de prueba",
        "Restaurante de prueba", "GMAIL"));

    ExpenseCategoryRecipientPatternResponse pattern = new ExpenseCategoryRecipientPatternResponse();
    pattern.setCode("CONTAINS");
    pattern.setValue("Restaurante");
    ExpenseCategoryResponse category = new ExpenseCategoryResponse();
    category.setId(categoryId);
    category.setName("Comidas");
    category.setRecipientPatterns(List.of(pattern));

    ExpenseRepository repository = mock(ExpenseRepository.class);
    ExpenseCategoryService categoryService = mock(ExpenseCategoryService.class);
    when(categoryService.findAllAssignableCategories(ownerId))
        .thenReturn(Uni.createFrom().item(new AssignableExpenseCategories("PEN", List.of(category), java.time.ZoneId.of("America/Lima"))));
    when(repository.search(any(MovementSearchCriteria.class))).thenReturn(Multi.createFrom().item(expense));
    when(repository.updateAssignedCategory(ownerId, expenseId, categoryId, "COMIDAS"))
        .thenReturn(Uni.createFrom().item(updated));
    ExpenseCategoryAssignmentServiceImpl service = new ExpenseCategoryAssignmentServiceImpl(
        repository, categoryService, Mappers.getMapper(ExpenseCategoryAssignmentMapper.class),
        assignmentProperties(120));

    // Act
    ExpenseUpdatedResponseDto response =
        service.assignCategories(ownerId, new ExpenseCategoryAssignmentRequestDto(true)).await().indefinitely();

    // Assert
    verify(repository).search(any(MovementSearchCriteria.class));
    verify(repository).updateAssignedCategory(ownerId, expenseId, categoryId, "COMIDAS");
    verifyNoMoreInteractions(repository);
    assertThat(response.getIds()).containsExactlyElementsOf(updated == 0 ? List.of() : List.of(expenseId.toHexString()));
  }

  private static ApplicationProperties assignmentProperties(int days) {
    ApplicationProperties properties = mock(ApplicationProperties.class);
    BusinessProperties business = mock(BusinessProperties.class);
    ExpenseProperties expenses = mock(ExpenseProperties.class);
    ExpenseProperties.Categories categories = mock(ExpenseProperties.Categories.class);
    when(properties.business()).thenReturn(business);
    when(business.expenses()).thenReturn(expenses);
    when(expenses.categories()).thenReturn(categories);
    when(categories.assignmentLookbackDays()).thenReturn(days);
    return properties;
  }
}
