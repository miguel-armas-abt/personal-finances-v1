package io.github.miguelarmasabt.commons.repository.google.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.INTERNAL_SERVER_ERROR;

public class RepeatedGmailPageTokenException extends GenericException {

  public RepeatedGmailPageTokenException() {
    super("1011", INTERNAL_SERVER_ERROR);
  }
}
