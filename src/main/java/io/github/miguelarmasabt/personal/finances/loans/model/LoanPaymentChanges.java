package io.github.miguelarmasabt.personal.finances.loans.model;

import java.math.BigDecimal;
import java.time.Instant;

public record LoanPaymentChanges(BigDecimal amount, Instant date, String comments) {
}
