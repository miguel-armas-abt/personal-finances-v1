package io.github.miguelarmasabt.personal.finances.commons.movements.repository;

import io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionDirection;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.aggregation.DailyMovementTotalsAggregation;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.criteria.MovementSearchCriteria;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

public interface MovementReadStore {

  Multi<MovementSnapshot> search(MovementSearchCriteria criteria);

  Multi<MovementSnapshot> searchBySortPagination(MovementSearchCriteria criteria, int limit, CursorEncoder.Cursor cursor);

  Uni<DailyMovementTotalsAggregation> getDailyTotals(String ownerId, Instant from, Instant to,
      List<String> knownCurrencies, ZoneId timeZone, TransactionDirection direction);
}
