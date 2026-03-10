package io.github.miguelarmasabt.personal.finances.loans.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;
import jakarta.ws.rs.core.Response;

public class ClosedLoanTermsException extends GenericException {

  public static final String CODE = "5005";

  public ClosedLoanTermsException() {
    super(CODE, Response.Status.CONFLICT);
  }
}
