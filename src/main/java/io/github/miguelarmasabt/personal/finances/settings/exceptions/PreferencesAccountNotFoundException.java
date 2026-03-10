package io.github.miguelarmasabt.personal.finances.settings.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.NOT_FOUND;

public class PreferencesAccountNotFoundException extends GenericException {

  public static final String CODE = "1008";

  public PreferencesAccountNotFoundException() {
    super(CODE, NOT_FOUND);
  }
}
