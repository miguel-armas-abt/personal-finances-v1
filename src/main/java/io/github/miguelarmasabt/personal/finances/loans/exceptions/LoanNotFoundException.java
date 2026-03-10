package io.github.miguelarmasabt.personal.finances.loans.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.NOT_FOUND;

public class LoanNotFoundException extends GenericException {

  public static final String CODE = "5001";

  public LoanNotFoundException() {
    super(CODE, NOT_FOUND);
  }
}
