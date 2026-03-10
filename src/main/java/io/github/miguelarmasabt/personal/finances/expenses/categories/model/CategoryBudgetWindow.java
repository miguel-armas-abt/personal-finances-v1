package io.github.miguelarmasabt.personal.finances.expenses.categories.model;

import io.github.miguelarmasabt.commons.utils.DateUtil;

import java.time.Instant;
import java.time.LocalDate;

public record CategoryBudgetWindow(LocalDate start, LocalDate endExclusive) {

  public static CategoryBudgetWindow current(CategoryBudgetPeriod period, LocalDate today) {
    return switch (period) {
      case MONTHLY -> {
        LocalDate start = today.withDayOfMonth(1);
        yield new CategoryBudgetWindow(start, start.plusMonths(1));
      }
      case ANNUAL -> {
        LocalDate start = today.withDayOfYear(1);
        yield new CategoryBudgetWindow(start, start.plusYears(1));
      }
    };
  }

  public Instant startInstant() {
    return start.atStartOfDay(DateUtil.LIMA_ZONE_ID).toInstant();
  }

  public Instant endExclusiveInstant() {
    return endExclusive.atStartOfDay(DateUtil.LIMA_ZONE_ID).toInstant();
  }
}
