package io.github.miguelarmasabt.personal.finances.commons.movements.mapper;

import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.DailyMovementTotalDto;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class DailyMovementTotalMapperTest {

  @Test
  void givenIncomesAndExpenses_whenSummarized_thenReturnsSignedNetForEveryDay() {
    DailyMovementTotalMapper mapper = new DailyMovementTotalMapper();
    CurrencyEntity currency = new CurrencyEntity();
    currency.setCode("PEN");
    currency.setDecimalPrecision(2);
    LocalDate start = LocalDate.of(2026, 12, 1);
    List<DailyMovementTotalDto> expenses = List.of(
        mapper.toDto(start, new BigDecimal("10.00"), currency),
        mapper.toDto(start.plusDays(1), new BigDecimal("20.00"), currency),
        mapper.toDto(start.plusDays(3), new BigDecimal("4.00"), currency));
    List<DailyMovementTotalDto> incomes = List.of(
        mapper.toDto(start, new BigDecimal("11.25"), currency),
        mapper.toDto(start.plusDays(2), new BigDecimal("30.00"), currency),
        mapper.toDto(start.plusDays(3), new BigDecimal("4.00"), currency));

    assertThat(mapper.toSummary(expenses, incomes, currency).getNetDays())
        .extracting(DailyMovementTotalDto::getDate, DailyMovementTotalDto::getTotalAmount, DailyMovementTotalDto::getCurrency)
        .containsExactly(tuple("2026-12-01", "1.25", "PEN"), tuple("2026-12-02", "-20.00", "PEN"),
            tuple("2026-12-03", "30.00", "PEN"), tuple("2026-12-04", "0.00", "PEN"));
  }
}
