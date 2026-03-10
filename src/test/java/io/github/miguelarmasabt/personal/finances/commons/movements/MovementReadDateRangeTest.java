package io.github.miguelarmasabt.personal.finances.commons.movements;

import io.github.miguelarmasabt.commons.exceptions.InvalidDateException;
import io.github.miguelarmasabt.personal.finances.auth.security.AuthenticatedUserProvider;
import io.github.miguelarmasabt.personal.finances.commons.movements.dto.params.MovementQueryParams;
import io.github.miguelarmasabt.personal.finances.commons.movements.dto.params.MovementSearchParams;
import io.github.miguelarmasabt.personal.finances.commons.movements.exceptions.InvalidMovementDateRangeException;
import io.github.miguelarmasabt.personal.finances.commons.movements.mapper.MovementSearchMapper;
import io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionDirection;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.MovementRepository;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.criteria.MovementSearchCriteria;
import io.github.miguelarmasabt.personal.finances.commons.movements.service.MovementQueries;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementSummary;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementSearchResponseDto;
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

class MovementReadDateRangeTest {

  private static final String OWNER_ID = "user@example.test";
  private static final String CURRENCY = "PEN";
  private static final Instant FROM = Instant.parse("2026-12-01T05:00:00Z");

  @Test
  @DisplayName("Given a future upper bound, when mapping a movement search, then keep the bound")
  void givenFutureUpperBound_WhenMapMovementSearch_ThenKeepBound() {
    MovementSearchMapper mapper = Mappers.getMapper(MovementSearchMapper.class);
    Instant to = Instant.now().plusSeconds(60).truncatedTo(ChronoUnit.SECONDS);
    MovementQueryParams params = mapper.toQueryParams(null, null, null, FROM.toString(), to.toString());

    MovementSearchCriteria criteria = mapper.toSearchCriteria(OWNER_ID, params);

    assertThat(criteria.getFrom()).isEqualTo(FROM);
    assertThat(criteria.getTo()).isEqualTo(to);
  }

  @Test
  @DisplayName("Given a future upper bound, when requesting the movement summary, then forward both bounds")
  void givenFutureUpperBound_WhenGetMovementSummary_ThenForwardBothBounds() {
    MovementQueries queries = mock(MovementQueries.class);
    MovementRestService restService = Mock.restService(queries);
    Instant to = Instant.now().plusSeconds(60).truncatedTo(ChronoUnit.SECONDS);
    MovementSummary expected = new MovementSummary();
    when(queries.getMovementSummary(OWNER_ID, FROM, to, CURRENCY)).thenReturn(Uni.createFrom().item(expected));

    MovementSummary summary = restService.getMovementSummary(
        null, null, null, FROM.toString(), to.toString(), CURRENCY).toCompletableFuture().join();

    assertThat(summary).isSameAs(expected);
    verify(queries).getMovementSummary(OWNER_ID, FROM, to, CURRENCY);
  }

  @Test
  @DisplayName("Given a malformed upper bound, when requesting the movement summary, then return the invalid date error")
  void givenMalformedUpperBound_WhenGetMovementSummary_ThenThrowInvalidDateException() {
    MovementRestService restService = Mock.restService(mock(MovementQueries.class));

    assertThatThrownBy(() -> restService.getMovementSummary(null, null, null, FROM.toString(), "not-a-date", CURRENCY))
        .isInstanceOf(InvalidDateException.class)
        .hasMessage(InvalidDateException.CODE);
  }

  @Test
  @DisplayName("Given an inverted range, when aggregating daily totals, then reject the range")
  void givenInvertedRange_WhenGetRepositoryDailyTotals_ThenRejectRange() {
    MovementRepository repository = new MovementRepository(null, null, null);

    assertThatThrownBy(() -> repository.getDailyTotals(OWNER_ID, FROM, FROM.minusSeconds(1), List.of(CURRENCY), java.time.ZoneOffset.UTC, TransactionDirection.EXPENSE))
        .isInstanceOf(InvalidMovementDateRangeException.class);
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(booleans = {false, true})
  @DisplayName("Given a movement search without filters, forward the undated option")
  void givenNoFilters_WhenSearchExpenses_ThenForwardUndatedOption(Boolean includeUndated) {
    MovementQueries queries = mock(MovementQueries.class);
    MovementRestService restService = Mock.restService(queries);
    MovementSearchResponseDto response = new MovementSearchResponseDto();
    when(queries.searchMovementsByCursorPagination(eq(OWNER_ID), any(MovementSearchParams.class)))
        .thenReturn(Uni.createFrom().item(response));

    MovementSearchResponseDto actual = restService.searchMovements(
        null, null, null, null, null, null, null, null, null, includeUndated, null, null).toCompletableFuture().join();

    ArgumentCaptor<MovementSearchParams> params = ArgumentCaptor.forClass(MovementSearchParams.class);
    verify(queries).searchMovementsByCursorPagination(eq(OWNER_ID), params.capture());
    assertThat(actual).isSameAs(response);
    assertThat(params.getValue().isIncludeUndated()).isEqualTo(Boolean.TRUE.equals(includeUndated));
    assertThat(params.getValue().getEncodedCursor()).isNull();
  }

  private static class Mock {

    static MovementRestService restService(MovementQueries queries) {
      AuthenticatedUserProvider authenticatedUserProvider = mock(AuthenticatedUserProvider.class);
      when(authenticatedUserProvider.userId()).thenReturn(OWNER_ID);
      MovementSearchMapper searchMapper = Mappers.getMapper(MovementSearchMapper.class);
      return new MovementRestService(authenticatedUserProvider, searchMapper, queries, null);
    }
  }
}
