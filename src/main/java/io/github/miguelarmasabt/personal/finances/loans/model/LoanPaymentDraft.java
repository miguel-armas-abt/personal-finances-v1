package io.github.miguelarmasabt.personal.finances.loans.model;

import java.math.BigDecimal;
import java.time.Instant;

public record LoanPaymentDraft(BigDecimal amount, Instant date, String comments, String transactionId,
                               String requestId) {
}
