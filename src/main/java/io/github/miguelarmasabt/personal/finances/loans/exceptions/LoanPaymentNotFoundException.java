package io.github.miguelarmasabt.personal.finances.loans.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.NOT_FOUND;

public class LoanPaymentNotFoundException extends GenericException {

  public LoanPaymentNotFoundException() {
    super("5007", NOT_FOUND);
  }
}
