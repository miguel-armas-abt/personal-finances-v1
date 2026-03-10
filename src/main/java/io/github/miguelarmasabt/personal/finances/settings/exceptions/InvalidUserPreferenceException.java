package io.github.miguelarmasabt.personal.finances.settings.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.BAD_REQUEST;

public class InvalidUserPreferenceException extends GenericException {

  public static final String CODE = "1007";

  public InvalidUserPreferenceException(String preference) {
    super(CODE, BAD_REQUEST, preference);
  }
}
