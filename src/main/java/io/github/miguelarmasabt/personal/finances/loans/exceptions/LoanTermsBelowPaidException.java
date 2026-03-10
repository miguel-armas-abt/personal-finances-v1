package io.github.miguelarmasabt.personal.finances.loans.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;
import jakarta.ws.rs.core.Response;

public class LoanTermsBelowPaidException extends GenericException {

  public static final String CODE = "5006";

  public LoanTermsBelowPaidException() {
    super(CODE, Response.Status.CONFLICT);
  }
}
