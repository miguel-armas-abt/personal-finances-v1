package io.github.miguelarmasabt.personal.finances.loans.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.CONFLICT;

public class LoanPaymentExceedsBalanceException extends GenericException {

  public static final String CODE = "5003";

  public LoanPaymentExceedsBalanceException() {
    super(CODE, CONFLICT);
  }
}
