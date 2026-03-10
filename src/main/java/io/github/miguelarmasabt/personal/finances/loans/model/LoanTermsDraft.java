package io.github.miguelarmasabt.personal.finances.loans.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record LoanTermsDraft(LocalDate dueDate, BigDecimal interest) {
}
