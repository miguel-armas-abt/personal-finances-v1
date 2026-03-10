package io.github.miguelarmasabt.personal.finances.commons.movements.sync.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.CONFLICT;

public class DuplicateGmailMovementException extends GenericException {

  public static final String CODE = "1009";

  public DuplicateGmailMovementException() {
    super(CODE, CONFLICT);
  }
}
