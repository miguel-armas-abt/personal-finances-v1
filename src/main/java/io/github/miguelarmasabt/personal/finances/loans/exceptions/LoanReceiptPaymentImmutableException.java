package io.github.miguelarmasabt.personal.finances.loans.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.CONFLICT;

public class LoanReceiptPaymentImmutableException extends GenericException {

  public LoanReceiptPaymentImmutableException() {
    super("5008", CONFLICT);
  }
}
