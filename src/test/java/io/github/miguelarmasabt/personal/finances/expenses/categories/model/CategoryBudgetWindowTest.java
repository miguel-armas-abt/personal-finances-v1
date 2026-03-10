package io.github.miguelarmasabt.personal.finances.expenses.categories.model;

import io.github.miguelarmasabt.commons.utils.DateUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class CategoryBudgetWindowTest {

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "MONTHLY | 2024-02-29T23:59:59Z | 2024-02-01 | 2024-03-01 | 2024-02-01T05:00:00Z | 2024-03-01T05:00:00Z",
      "MONTHLY | 2024-03-01T04:59:59Z | 2024-02-01 | 2024-03-01 | 2024-02-01T05:00:00Z | 2024-03-01T05:00:00Z",
      "MONTHLY | 2024-03-01T05:00:00Z | 2024-03-01 | 2024-04-01 | 2024-03-01T05:00:00Z | 2024-04-01T05:00:00Z",
      "ANNUAL | 2027-06-10T00:00:00Z | 2027-01-01 | 2028-01-01 | 2027-01-01T05:00:00Z | 2028-01-01T05:00:00Z",
      "ANNUAL | 2027-01-01T04:59:59Z | 2026-01-01 | 2027-01-01 | 2026-01-01T05:00:00Z | 2027-01-01T05:00:00Z",
      "ANNUAL | 2027-01-01T05:00:00Z | 2027-01-01 | 2028-01-01 | 2027-01-01T05:00:00Z | 2028-01-01T05:00:00Z"
  })
  @DisplayName("Monthly and annual budget windows roll over at Lima midnight")
  void givenCurrentInstant_WhenFindingBudgetWindow_ThenUseLimaCalendarBoundaries(
      CategoryBudgetPeriod period, String now, String start, String endExclusive, String startUtc,
      String endExclusiveUtc) {
    // Arrange
    LocalDate today = Instant.parse(now).atZone(DateUtil.LIMA_ZONE_ID).toLocalDate();

    // Act
    CategoryBudgetWindow window = CategoryBudgetWindow.current(period, today);

    // Assert
    assertThat(window.start()).isEqualTo(LocalDate.parse(start));
    assertThat(window.endExclusive()).isEqualTo(LocalDate.parse(endExclusive));
    assertThat(window.startInstant()).isEqualTo(Instant.parse(startUtc));
    assertThat(window.endExclusiveInstant()).isEqualTo(Instant.parse(endExclusiveUtc));
  }
}
