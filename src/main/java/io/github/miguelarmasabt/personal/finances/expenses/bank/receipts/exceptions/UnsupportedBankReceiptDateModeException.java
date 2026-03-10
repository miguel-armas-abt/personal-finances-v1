package io.github.miguelarmasabt.personal.finances.expenses.bank.receipts.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.INTERNAL_SERVER_ERROR;

public class UnsupportedBankReceiptDateModeException extends GenericException {

  public static final String CODE = "2102";

  public UnsupportedBankReceiptDateModeException(String mode) {
    super(CODE, INTERNAL_SERVER_ERROR, mode);
  }
}
