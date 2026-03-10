package io.github.miguelarmasabt.personal.finances.commons.receipts.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.CONFLICT;

public class NoSuchHeaderFromException extends GenericException {

  public static final String CODE = "2100";

  public NoSuchHeaderFromException() {
    super(CODE, CONFLICT);
  }
}
