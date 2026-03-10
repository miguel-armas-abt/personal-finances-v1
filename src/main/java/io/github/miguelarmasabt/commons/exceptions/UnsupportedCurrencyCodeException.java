package io.github.miguelarmasabt.commons.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.BAD_REQUEST;

public class UnsupportedCurrencyCodeException extends GenericException {

  public static final String CODE = "1002";

  public UnsupportedCurrencyCodeException(String currencyCode) {
    super(CODE, BAD_REQUEST, currencyCode);
  }
}
