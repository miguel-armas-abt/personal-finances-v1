package io.github.miguelarmasabt.personal.finances.loans.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.BAD_REQUEST;

public class InvalidLoanException extends GenericException {

  public static final String CODE = "5000";

  public InvalidLoanException() {
    super(CODE, BAD_REQUEST);
  }
}
