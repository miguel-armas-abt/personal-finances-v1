package io.github.miguelarmasabt.commons.repository.google.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.INTERNAL_SERVER_ERROR;

public class MissingGmailPageException extends GenericException {

  public MissingGmailPageException() {
    super("1010", INTERNAL_SERVER_ERROR);
  }
}
