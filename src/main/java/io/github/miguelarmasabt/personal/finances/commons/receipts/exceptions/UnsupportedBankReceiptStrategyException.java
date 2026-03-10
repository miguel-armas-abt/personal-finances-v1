package io.github.miguelarmasabt.personal.finances.commons.receipts.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.INTERNAL_SERVER_ERROR;

public class UnsupportedBankReceiptStrategyException extends GenericException {

  public static final String CODE = "2101";

  public UnsupportedBankReceiptStrategyException(String from, String subject) {
    super(CODE, INTERNAL_SERVER_ERROR, from, subject);
  }
}
