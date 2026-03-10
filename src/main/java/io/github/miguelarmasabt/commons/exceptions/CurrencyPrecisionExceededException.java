package io.github.miguelarmasabt.commons.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.BAD_REQUEST;

public class CurrencyPrecisionExceededException extends GenericException {
  public static final String CODE = "1006";

  public CurrencyPrecisionExceededException(String currencyCode, int precision) {
    super(CODE, BAD_REQUEST, currencyCode, String.valueOf(precision));
  }
}
