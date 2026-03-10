package io.github.miguelarmasabt.personal.finances.expenses.categories.service.impl;

import io.github.miguelarmasabt.commons.properties.ApplicationProperties;
import io.github.miguelarmasabt.commons.properties.business.BusinessProperties;
import io.github.miguelarmasabt.commons.properties.business.expenses.ExpenseProperties;
import io.github.miguelarmasabt.personal.finances.expenses.categories.dto.request.ExpenseCategoryAssignmentRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.categories.mapper.ExpenseCategoryAssignmentMapper;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.AssignableExpenseCategories;
import io.github.miguelarmasabt.personal.finances.expenses.categories.service.ExpenseCategoryService;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseRepository;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.criteria.ExpenseSearchCriteria;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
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
import static org.mockito.Mockito.when;

class ExpenseCategoryAssignmentServiceImplTest {

  @ParameterizedTest
  @ValueSource(ints = {30, 120})
  @DisplayName("Given a configured lookback, when assigning categories, then search within that period")
  void givenConfiguredLookback_WhenAssignCategories_ThenSearchWithinThatPeriod(int days) {
    ExpenseRepository repository = mock(ExpenseRepository.class);
    ExpenseCategoryService categoryService = mock(ExpenseCategoryService.class);
    ApplicationProperties properties = mock(ApplicationProperties.class);
    BusinessProperties business = mock(BusinessProperties.class);
    ExpenseProperties expenses = mock(ExpenseProperties.class);
    ExpenseProperties.Categories categories = mock(ExpenseProperties.Categories.class);
    when(properties.business()).thenReturn(business);
    when(business.expenses()).thenReturn(expenses);
    when(expenses.categories()).thenReturn(categories);
    when(categories.assignmentLookbackDays()).thenReturn(days);
    String ownerId = "owner-id";
    when(categoryService.findAllAssignableCategories(ownerId))
        .thenReturn(Uni.createFrom().item(new AssignableExpenseCategories("PEN", List.of())));
    when(repository.search(any(ExpenseSearchCriteria.class))).thenReturn(Multi.createFrom().empty());
    ExpenseCategoryAssignmentServiceImpl service = new ExpenseCategoryAssignmentServiceImpl(
        repository, categoryService, Mappers.getMapper(ExpenseCategoryAssignmentMapper.class), properties);

    Instant earliest = Instant.now().minus(days, ChronoUnit.DAYS);
    service.assignCategories(ownerId, new ExpenseCategoryAssignmentRequestDto(false)).await().indefinitely();
    Instant latest = Instant.now().minus(days, ChronoUnit.DAYS);

    ArgumentCaptor<ExpenseSearchCriteria> criteria = ArgumentCaptor.forClass(ExpenseSearchCriteria.class);
    verify(repository).search(criteria.capture());
    assertThat(criteria.getValue().getOwnerId()).isEqualTo(ownerId);
    assertThat(criteria.getValue().getFrom()).isAfterOrEqualTo(earliest).isBeforeOrEqualTo(latest);
  }
}
