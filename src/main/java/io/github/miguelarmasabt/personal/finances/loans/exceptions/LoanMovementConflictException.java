package io.github.miguelarmasabt.personal.finances.loans.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.CONFLICT;

public class LoanMovementConflictException extends GenericException {

  public static final String CODE = "5002";

  public LoanMovementConflictException() {
    super(CODE, CONFLICT);
  }
}
