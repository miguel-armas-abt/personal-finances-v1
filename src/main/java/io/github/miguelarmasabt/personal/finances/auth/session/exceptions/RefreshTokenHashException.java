package io.github.miguelarmasabt.personal.finances.auth.session.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.INTERNAL_SERVER_ERROR;

public class RefreshTokenHashException extends GenericException {

  public RefreshTokenHashException(Throwable cause) {
    super("3200", INTERNAL_SERVER_ERROR, cause);
  }
}
