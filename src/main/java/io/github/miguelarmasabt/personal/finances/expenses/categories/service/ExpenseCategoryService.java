package io.github.miguelarmasabt.personal.finances.expenses.categories.service;

import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseBudgetSummary;
import io.github.miguelarmasabt.personal.finances.expenses.categories.dto.request.ExpenseCategoryRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.AssignableExpenseCategories;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryResponse;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;

import java.util.List;

public interface ExpenseCategoryService {

  Uni<ExpenseBudgetSummary> getBudgetSummary(String ownerId);

  Uni<List<ExpenseCategoryResponse>> findAllCategories(String ownerId);

  Uni<AssignableExpenseCategories> findAllAssignableCategories(String ownerId);

  Uni<ExpenseCategoryResponse> getCategory(String ownerId, String categoryId);

  Uni<ExpenseCategoryResponse> createCategory(String ownerId, @Valid ExpenseCategoryRequestDto request);

  Uni<ExpenseCategoryResponse> updateCategory(String ownerId, String categoryId,
      @Valid ExpenseCategoryRequestDto request, boolean updateExistingExpenses);

  Uni<Void> deleteCategory(String ownerId, String categoryId);
}
