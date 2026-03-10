package io.github.miguelarmasabt.personal.finances.expenses.crud.mapper;

import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.DailyExpenseTotalDto;
import jakarta.enterprise.context.ApplicationScoped;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

@ApplicationScoped
public class DailyExpenseTotalMapper {
  public DailyExpenseTotalDto toDto(LocalDate date, BigDecimal totalAmount, CurrencyEntity currency) {
    DailyExpenseTotalDto dto = new DailyExpenseTotalDto();
    dto.setDate(date.toString());
    dto.setTotalAmount(totalAmount.setScale(currency.getDecimalPrecision(), RoundingMode.HALF_UP).toPlainString());
    dto.setCurrency(currency.getCode());
    return dto;
  }
}
