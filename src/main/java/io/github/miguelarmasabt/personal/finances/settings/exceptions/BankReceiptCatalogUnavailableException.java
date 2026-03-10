package io.github.miguelarmasabt.personal.finances.settings.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.INTERNAL_SERVER_ERROR;

public class BankReceiptCatalogUnavailableException extends GenericException {

  public BankReceiptCatalogUnavailableException() {
    super("1012", INTERNAL_SERVER_ERROR);
  }
}
