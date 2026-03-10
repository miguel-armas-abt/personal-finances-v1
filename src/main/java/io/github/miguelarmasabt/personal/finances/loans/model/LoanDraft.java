package io.github.miguelarmasabt.personal.finances.loans.model;

import java.math.BigDecimal;
import java.time.Instant;

public record LoanDraft(LoanSide side, String counterparty, String currency, BigDecimal principal,
                        BigDecimal interest, String dueDate, Instant date, String comments,
                        String transactionId, String requestId) {
}
