package io.github.miguelarmasabt.personal.finances.expenses.categories.model;

import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryResponse;

import java.time.ZoneId;
import java.util.List;

public record AssignableExpenseCategories(String currency, List<ExpenseCategoryResponse> categories, ZoneId timeZone) {
}
