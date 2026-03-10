package io.github.miguelarmasabt.personal.finances.commons.movements.service;

import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementSummary;
import io.github.miguelarmasabt.personal.finances.commons.movements.dto.params.MovementQueryParams;
import io.github.miguelarmasabt.personal.finances.commons.movements.dto.params.MovementSearchParams;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementResponseDto;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementSearchResponseDto;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

import java.time.Instant;

public interface MovementQueries {

  Multi<MovementResponseDto> searchMovements(String ownerId, MovementQueryParams params);

  Uni<MovementSearchResponseDto> searchMovementsByCursorPagination(String ownerId, MovementSearchParams params);

  Uni<MovementSummary> getMovementSummary(String ownerId, Instant from, Instant to, String targetCurrency);

}
