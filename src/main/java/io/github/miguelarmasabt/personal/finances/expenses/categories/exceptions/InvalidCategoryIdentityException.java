package io.github.miguelarmasabt.personal.finances.expenses.categories.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.BAD_REQUEST;

public class InvalidCategoryIdentityException extends GenericException {

  public static final String CODE = "2203";

  public InvalidCategoryIdentityException() {
    super(CODE, BAD_REQUEST);
  }
}
