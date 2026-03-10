package io.github.miguelarmasabt.personal.finances.auth.session.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.UNAUTHORIZED;

public class InvalidAccessTokenIdentityException extends GenericException {

  public InvalidAccessTokenIdentityException() {
    super("3201", UNAUTHORIZED);
  }
}
