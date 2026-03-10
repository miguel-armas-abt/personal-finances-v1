package io.github.miguelarmasabt.personal.finances.expenses.crud.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.BAD_REQUEST;

public class InvalidExpenseDateRangeException extends GenericException {
  public static final String CODE = "2301";

  public InvalidExpenseDateRangeException() {
    super(CODE, BAD_REQUEST);
  }
}
