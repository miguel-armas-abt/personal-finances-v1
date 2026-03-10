package io.github.miguelarmasabt.personal.finances.commons.movements.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.BAD_REQUEST;

public class InvalidMovementDateRangeException extends GenericException {
  public static final String CODE = "2301";

  public InvalidMovementDateRangeException() {
    super(CODE, BAD_REQUEST);
  }
}
