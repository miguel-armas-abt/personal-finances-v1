package io.github.miguelarmasabt.personal.finances.loans.model;

import io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionDirection;

public enum LoanSide {
  RECEIVABLE(TransactionDirection.EXPENSE, TransactionDirection.INCOME),
  PAYABLE(TransactionDirection.INCOME, TransactionDirection.EXPENSE);

  private final TransactionDirection principalDirection;
  private final TransactionDirection paymentDirection;

  LoanSide(TransactionDirection principalDirection, TransactionDirection paymentDirection) {
    this.principalDirection = principalDirection;
    this.paymentDirection = paymentDirection;
  }

  public TransactionDirection principalDirection() {
    return principalDirection;
  }

  public TransactionDirection paymentDirection() {
    return paymentDirection;
  }
}
