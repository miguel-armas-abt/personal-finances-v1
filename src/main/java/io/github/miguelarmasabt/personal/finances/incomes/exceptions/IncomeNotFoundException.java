package io.github.miguelarmasabt.personal.finances.incomes.exceptions;

import io.github.miguelarmasabt.error.exceptions.GenericException;

import static jakarta.ws.rs.core.Response.Status.NOT_FOUND;

public class IncomeNotFoundException extends GenericException {

  public IncomeNotFoundException(String incomeId) {
    super("6000", NOT_FOUND, incomeId);
  }
}
