package io.github.miguelarmasabt.personal.finances.commons.movements.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.NOT_FOUND;

public class MovementNotFoundException extends GenericException {

  public static final String CODE = "2300";

  public MovementNotFoundException(String id) {
    super(CODE, NOT_FOUND, id);
  }
}
