package io.github.miguelarmasabt.personal.finances.expenses.categories.service.impl;

import io.github.miguelarmasabt.commons.properties.ApplicationProperties;
import io.github.miguelarmasabt.personal.finances.expenses.categories.dto.request.ExpenseCategoryAssignmentRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.categories.mapper.ExpenseCategoryAssignmentMapper;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.AssignableExpenseCategories;
import io.github.miguelarmasabt.personal.finances.expenses.categories.service.ExpenseCategoryAssignmentService;
import io.github.miguelarmasabt.personal.finances.expenses.categories.service.ExpenseCategoryService;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseRepository;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.entity.ExpenseEntity;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseUpdatedResponseDto;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

@ApplicationScoped
@RequiredArgsConstructor
public class ExpenseCategoryAssignmentServiceImpl implements ExpenseCategoryAssignmentService {

  private static final int CATEGORY_ASSIGNMENT_CONCURRENCY = 10;

  private final ExpenseRepository expenseRepository;
  private final ExpenseCategoryService categoryService;
  private final ExpenseCategoryAssignmentMapper assignmentMapper;
  private final ApplicationProperties properties;

  @Override
  public Uni<ExpenseUpdatedResponseDto> assignCategories(String ownerId,
                                                         ExpenseCategoryAssignmentRequestDto assignmentRequest) {
    int lookbackDays = properties.business().expenses().categories().assignmentLookbackDays();
    Instant from = Instant.now().minus(lookbackDays, ChronoUnit.DAYS);
    boolean overwriteExistingCategories = assignmentRequest.isOverwriteExistingCategories();

    return categoryService.findAllAssignableCategories(ownerId)
        .flatMap(categories -> expenseRepository.search(assignmentMapper.toSearchCriteria(ownerId, from))
            .select().where(expense -> Objects.nonNull(expense) && Objects.nonNull(expense.getId()))
            .onItem().transformToMulti(expense -> assignCategoriesIfNeeded(
                ownerId, expense, overwriteExistingCategories, categories))
            .merge(CATEGORY_ASSIGNMENT_CONCURRENCY)
            .collect().asList()
            .map(assignmentMapper::toUpdatedResponse));
  }

  private Multi<String> assignCategoriesIfNeeded(String ownerId, ExpenseEntity expense,
                                                 boolean overwriteExistingCategories,
                                                 AssignableExpenseCategories categories) {

    return assignmentMapper.assignCategory(expense, categories, overwriteExistingCategories)
        .map(resolvedExpense -> {
          ExpenseEntity.ExpenseDetail detail = resolvedExpense.getDetail();
          return expenseRepository.updateAssignedCategory(ownerId, expense.getId(), detail.getCategoryId(),
                  detail.getCategory())
              .toMulti()
              .select().where(updated -> updated > 0)
              .map(_ -> expense.getId().toHexString());
        })
        .orElseGet(() -> Multi.createFrom().empty());
  }
}
