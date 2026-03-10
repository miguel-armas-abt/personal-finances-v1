package io.github.miguelarmasabt.personal.finances.expenses.categories.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.NOT_FOUND;

public class ExpenseCategoryNotFoundException extends GenericException {

  public static final String CODE = "2204";

  public ExpenseCategoryNotFoundException(String categoryId) {
    super(CODE, NOT_FOUND, categoryId);
  }
}
