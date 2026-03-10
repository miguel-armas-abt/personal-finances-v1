package io.github.miguelarmasabt.personal.finances.commons.movements.mapper;

import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementDirectionSummary;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementSummary;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.DailyMovementTotalDto;
import jakarta.enterprise.context.ApplicationScoped;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@ApplicationScoped
public class DailyMovementTotalMapper {
  public DailyMovementTotalDto toDto(LocalDate date, BigDecimal totalAmount, CurrencyEntity currency) {
    DailyMovementTotalDto dto = new DailyMovementTotalDto();
    dto.setDate(date.toString());
    dto.setTotalAmount(totalAmount.setScale(currency.getDecimalPrecision(), RoundingMode.HALF_UP).toPlainString());
    dto.setCurrency(currency.getCode());
    return dto;
  }

  public MovementSummary toSummary(List<DailyMovementTotalDto> expenses, List<DailyMovementTotalDto> incomes,
      CurrencyEntity currency) {
    MovementSummary result = new MovementSummary();
    result.setExpenses(summarize(expenses, currency));
    result.setIncomes(summarize(incomes, currency));
    Map<LocalDate, BigDecimal> netByDay = new TreeMap<>();
    expenses.forEach(day -> netByDay.merge(LocalDate.parse(day.getDate()),
        new BigDecimal(day.getTotalAmount()).negate(), BigDecimal::add));
    incomes.forEach(day -> netByDay.merge(LocalDate.parse(day.getDate()),
        new BigDecimal(day.getTotalAmount()), BigDecimal::add));
    result.setNetDays(netByDay.entrySet().stream()
        .map(day -> toDto(day.getKey(), day.getValue(), currency))
        .toList());
    return result;
  }

  private MovementDirectionSummary summarize(List<DailyMovementTotalDto> days, CurrencyEntity currency) {
    BigDecimal total = days.stream().map(day -> new BigDecimal(day.getTotalAmount()))
        .reduce(BigDecimal.ZERO, BigDecimal::add);
    MovementDirectionSummary result = new MovementDirectionSummary();
    result.setTotalAmount(total.setScale(currency.getDecimalPrecision(), RoundingMode.UNNECESSARY).toPlainString());
    result.setDays(days);
    return result;
  }
}
