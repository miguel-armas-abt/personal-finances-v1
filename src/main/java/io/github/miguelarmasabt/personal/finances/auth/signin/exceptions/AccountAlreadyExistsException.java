package io.github.miguelarmasabt.personal.finances.auth.signin.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;
import jakarta.ws.rs.core.Response;

public class AccountAlreadyExistsException extends GenericException {

  public static final String CODE = "3000";

  public AccountAlreadyExistsException(String identifier) {
    super(CODE, Response.Status.CONFLICT, identifier);
  }
}
