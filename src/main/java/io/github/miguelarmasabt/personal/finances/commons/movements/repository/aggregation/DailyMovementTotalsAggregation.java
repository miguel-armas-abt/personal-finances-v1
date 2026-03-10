package io.github.miguelarmasabt.personal.finances.commons.movements.repository.aggregation;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class DailyMovementTotalsAggregation {

  private List<DailyTotal> days;

  @Setter
  @Getter
  @AllArgsConstructor
  @NoArgsConstructor
  public static class DailyTotal {
    private LocalDate date;
    private List<CurrencyTotal> totalsByCurrency;
  }

  @Setter
  @Getter
  @AllArgsConstructor
  @NoArgsConstructor
  public static class CurrencyTotal {
    private String currency;
    private BigDecimal total;
    private int expenseCount;
  }
}
