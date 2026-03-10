package io.github.miguelarmasabt.personal.finances.expenses.categories.model;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

public record CategoryBudgetWindow(LocalDate start, LocalDate endExclusive, ZoneId timeZone) {

  public static CategoryBudgetWindow current(CategoryBudgetPeriod period, LocalDate today, ZoneId timeZone) {
    return switch (period) {
      case MONTHLY -> {
        LocalDate start = today.withDayOfMonth(1);
        yield new CategoryBudgetWindow(start, start.plusMonths(1), timeZone);
      }
      case ANNUAL -> {
        LocalDate start = today.withDayOfYear(1);
        yield new CategoryBudgetWindow(start, start.plusYears(1), timeZone);
      }
    };
  }

  public Instant startInstant() {
    return start.atStartOfDay(timeZone).toInstant();
  }

  public Instant endExclusiveInstant() {
    return endExclusive.atStartOfDay(timeZone).toInstant();
  }
}
