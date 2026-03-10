package io.github.miguelarmasabt.personal.finances.auth.signin.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;
import jakarta.ws.rs.core.Response;

public class GoogleEmailNotVerifiedException extends GenericException {

  public static final String CODE = "3002";

  public GoogleEmailNotVerifiedException(String identifier) {
    super(CODE, Response.Status.UNAUTHORIZED, identifier);
  }
}
