package io.github.miguelarmasabt.personal.finances.expenses;

import io.github.miguelarmasabt.commons.exceptions.InvalidDateException;
import io.github.miguelarmasabt.personal.finances.auth.security.AuthenticatedUserProvider;
import io.github.miguelarmasabt.personal.finances.expenses.crud.dto.params.ExpenseQueryParams;
import io.github.miguelarmasabt.personal.finances.expenses.crud.dto.params.ExpenseSearchParams;
import io.github.miguelarmasabt.personal.finances.expenses.crud.exceptions.InvalidExpenseDateRangeException;
import io.github.miguelarmasabt.personal.finances.expenses.crud.mapper.ExpenseSearchMapper;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseRepository;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.criteria.ExpenseSearchCriteria;
import io.github.miguelarmasabt.personal.finances.expenses.crud.service.ExpenseService;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.DailyExpenseTotalDto;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseSearchResponseDto;
import io.smallrye.mutiny.Uni;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ExpenseReadDateRangeTest {

  private static final String OWNER_ID = "user@example.test";
  private static final String CURRENCY = "PEN";
  private static final Instant FROM = Instant.parse("2026-12-01T05:00:00Z");

  @Test
  @DisplayName("Given a future upper bound, when mapping an expense search, then keep the bound")
  void givenFutureUpperBound_WhenMapExpenseSearch_ThenKeepBound() {
    ExpenseSearchMapper mapper = Mappers.getMapper(ExpenseSearchMapper.class);
    Instant to = Instant.now().plusSeconds(60).truncatedTo(ChronoUnit.SECONDS);
    ExpenseQueryParams params = mapper.toQueryParams(null, null, null, FROM.toString(), to.toString());

    ExpenseSearchCriteria criteria = mapper.toSearchCriteria(OWNER_ID, params);

    assertThat(criteria.getFrom()).isEqualTo(FROM);
    assertThat(criteria.getTo()).isEqualTo(to);
  }

  @Test
  @DisplayName("Given a future upper bound, when requesting daily totals, then forward both bounds")
  void givenFutureUpperBound_WhenGetDailyTotals_ThenForwardBothBounds() {
    ExpenseService expenseService = mock(ExpenseService.class);
    ExpenseRestService restService = Mock.restService(expenseService);
    Instant to = Instant.now().plusSeconds(60).truncatedTo(ChronoUnit.SECONDS);
    when(expenseService.getDailyTotals(OWNER_ID, FROM, to, CURRENCY))
        .thenReturn(Uni.createFrom().item(List.of()));

    List<DailyExpenseTotalDto> totals = restService.getDailyExpenseTotals(
        null, null, null, FROM.toString(), to.toString(), CURRENCY).toCompletableFuture().join();

    assertThat(totals).isEmpty();
    verify(expenseService).getDailyTotals(OWNER_ID, FROM, to, CURRENCY);
  }

  @Test
  @DisplayName("Given a malformed upper bound, when requesting daily totals, then return the invalid date error")
  void givenMalformedUpperBound_WhenGetDailyTotals_ThenThrowInvalidDateException() {
    ExpenseRestService restService = Mock.restService(mock(ExpenseService.class));

    assertThatThrownBy(() -> restService.getDailyExpenseTotals(null, null, null, FROM.toString(), "not-a-date", CURRENCY))
        .isInstanceOf(InvalidDateException.class)
        .hasMessage(InvalidDateException.CODE);
  }

  @Test
  @DisplayName("Given an inverted range, when aggregating daily totals, then reject the range")
  void givenInvertedRange_WhenGetRepositoryDailyTotals_ThenRejectRange() {
    ExpenseRepository repository = new ExpenseRepository();

    assertThatThrownBy(() -> repository.getDailyTotals(OWNER_ID, FROM, FROM.minusSeconds(1), List.of(CURRENCY)))
        .isInstanceOf(InvalidExpenseDateRangeException.class);
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(booleans = {false, true})
  @DisplayName("Given an expense search without filters, forward the undated option")
  void givenNoFilters_WhenSearchExpenses_ThenForwardUndatedOption(Boolean includeUndated) {
    ExpenseService expenseService = mock(ExpenseService.class);
    ExpenseRestService restService = Mock.restService(expenseService);
    ExpenseSearchResponseDto response = new ExpenseSearchResponseDto();
    when(expenseService.searchExpensesByCursorPagination(eq(OWNER_ID), any(ExpenseSearchParams.class)))
        .thenReturn(Uni.createFrom().item(response));

    ExpenseSearchResponseDto actual = restService.searchExpenses(
        null, null, null, null, null, null, null, null, includeUndated, null).toCompletableFuture().join();

    ArgumentCaptor<ExpenseSearchParams> params = ArgumentCaptor.forClass(ExpenseSearchParams.class);
    verify(expenseService).searchExpensesByCursorPagination(eq(OWNER_ID), params.capture());
    assertThat(actual).isSameAs(response);
    assertThat(params.getValue().isIncludeUndated()).isEqualTo(Boolean.TRUE.equals(includeUndated));
    assertThat(params.getValue().getEncodedCursor()).isNull();
  }

  private static class Mock {

    static ExpenseRestService restService(ExpenseService expenseService) {
      AuthenticatedUserProvider authenticatedUserProvider = mock(AuthenticatedUserProvider.class);
      when(authenticatedUserProvider.userId()).thenReturn(OWNER_ID);
      ExpenseSearchMapper searchMapper = Mappers.getMapper(ExpenseSearchMapper.class);
      return new ExpenseRestService(null, authenticatedUserProvider, searchMapper, expenseService,
          null, null, null, null, null);
    }
  }
}
