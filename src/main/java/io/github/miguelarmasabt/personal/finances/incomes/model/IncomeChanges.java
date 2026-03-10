package io.github.miguelarmasabt.personal.finances.incomes.model;

import java.math.BigDecimal;
import java.time.Instant;

public record IncomeChanges(Instant date, String currency, BigDecimal amount, String source, String comments,
                            String type, IncomeCadence cadence) {
}
