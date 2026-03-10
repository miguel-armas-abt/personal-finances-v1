package io.github.miguelarmasabt.personal.finances.expenses.categories.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.BAD_REQUEST;

public class InvalidCategoryMatchingException extends GenericException {

  public static final String CODE = "2201";

  public InvalidCategoryMatchingException(String categoryName) {
    super(CODE, BAD_REQUEST, categoryName);
  }
}
