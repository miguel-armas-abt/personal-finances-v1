package io.github.miguelarmasabt.personal.finances.commons.movements.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.CONFLICT;

public class TransactionConflictException extends GenericException {
  public static final String CODE = "2090";

  public TransactionConflictException() {
    super(CODE, CONFLICT);
  }
}
