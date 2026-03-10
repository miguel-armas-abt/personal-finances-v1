package io.github.miguelarmasabt.personal.finances.commons.movements.repository;

import com.mongodb.client.model.Accumulators;
import com.mongodb.client.model.Aggregates;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Projections;
import com.mongodb.client.model.Sorts;
import io.github.miguelarmasabt.personal.finances.commons.movements.exceptions.InvalidMovementDateRangeException;
import io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionDirection;
import io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionScope;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.aggregation.DailyMovementTotalsAggregation;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.criteria.MovementSearchCriteria;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseRepository;
import io.github.miguelarmasabt.personal.finances.incomes.repository.IncomeRepository;
import io.github.miguelarmasabt.personal.finances.incomes.repository.IncomeEntity;
import io.quarkus.mongodb.reactive.ReactiveMongoCollection;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.bson.conversions.Bson;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

@ApplicationScoped
@RequiredArgsConstructor
public class MovementRepository implements MovementReadStore {

  private static final String FIELD_OWNER_ID = "ownerId";
  private static final String FIELD_DATE = "date";
  private static final String FIELD_AMOUNT = "amount";
  private static final String FIELD_CURRENCY = "currency";
  private static final String AGG_FIELD_CURRENCY = "currency";
  private static final String AGG_FIELD_TOTAL = "total";

  private final ExpenseRepository expenses;
  private final IncomeRepository incomes;
  private final MovementPersistenceMapper mapper;

  @Override
  public Multi<MovementSnapshot> search(MovementSearchCriteria criteria) {
    return search(criteria, null, 0);
  }

  @Override
  public Multi<MovementSnapshot> searchBySortPagination(MovementSearchCriteria criteria, int limit,
      CursorEncoder.Cursor cursor) {
    return search(criteria, cursor, limit + 1);
  }

  private Multi<MovementSnapshot> search(MovementSearchCriteria criteria, CursorEncoder.Cursor cursor, int limit) {
    Bson filter = MovementMongoFilters.searchFilter(criteria, cursor);
    if (criteria.getDirection() == TransactionScope.INCOME) {
      return collection(TransactionDirection.INCOME)
          .aggregate(movementPipeline(filter, TransactionDirection.INCOME, limit)).map(mapper::fromBson);
    }
    List<Bson> pipeline = new ArrayList<>(movementPipeline(filter, TransactionDirection.EXPENSE, limit));
    if (criteria.getDirection() == TransactionScope.ALL) {
      pipeline.add(Aggregates.unionWith(IncomeEntity.COLLECTION,
          movementPipeline(filter, TransactionDirection.INCOME, limit)));
      appendOrderAndLimit(pipeline, limit);
    }
    return collection(TransactionDirection.EXPENSE).aggregate(pipeline).map(mapper::fromBson);
  }

  static List<Bson> movementPipeline(Bson filter, TransactionDirection direction, int limit) {
    List<Bson> pipeline = new ArrayList<>();
    pipeline.add(Aggregates.match(filter));
    appendOrderAndLimit(pipeline, limit);
    pipeline.add(new Document("$set", new Document("direction", direction.name())));
    return pipeline;
  }

  private static void appendOrderAndLimit(List<Bson> pipeline, int limit) {
    pipeline.add(Aggregates.sort(MovementMongoFilters.sortByDate()));
    if (limit > 0) {
      pipeline.add(Aggregates.limit(limit));
    }
  }

  private ReactiveMongoCollection<Document> collection(TransactionDirection direction) {
    return direction == TransactionDirection.INCOME ? incomes.mongoCollection().withDocumentClass(Document.class)
        : expenses.mongoCollection().withDocumentClass(Document.class);
  }

  @Override
  public Uni<DailyMovementTotalsAggregation> getDailyTotals(String ownerId, Instant from, Instant to,
      List<String> knownCurrencies, ZoneId timeZone, TransactionDirection direction) {
    MovementMongoFilters.validateOwnerId(ownerId);
    if (Objects.isNull(from) || Objects.isNull(to) || from.isAfter(to)) {
      throw new InvalidMovementDateRangeException();
    }
    return collection(direction).aggregate(buildDailyTotalsPipeline(ownerId, from, to, knownCurrencies, timeZone))
        .collect().asList().map(this::toDailyTotalsResponse);
  }

  private static List<Bson> buildDailyTotalsPipeline(String ownerId, Instant from, Instant to,
                                                     List<String> knownCurrencies, ZoneId timeZone) {
    if (Objects.isNull(knownCurrencies) || knownCurrencies.isEmpty()) {
      return List.of(Aggregates.match(Filters.eq(FIELD_OWNER_ID, "__no_enabled_currency__")));
    }
    Document localDate = new Document("$dateToString", new Document("format", "%Y-%m-%d")
        .append("date", "$" + FIELD_DATE)
        .append("timezone", ZoneOffset.UTC.equals(timeZone) ? "UTC" : timeZone.getId()));

    return List.of(
        Aggregates.match(Filters.and(
            Filters.eq(FIELD_OWNER_ID, ownerId),
            Filters.gte(FIELD_DATE, from),
            Filters.lte(FIELD_DATE, to),
            Filters.gt(FIELD_AMOUNT, BigDecimal.ZERO),
            Filters.in(FIELD_CURRENCY, knownCurrencies)
        )),
        Aggregates.group(
            new Document("date", localDate)
                .append(AGG_FIELD_CURRENCY, "$" + FIELD_CURRENCY),
            Accumulators.sum(AGG_FIELD_TOTAL, "$" + FIELD_AMOUNT),
            Accumulators.sum("expenseCount", 1)
        ),
        Aggregates.project(Projections.fields(
            Projections.excludeId(),
            Projections.computed("date", "$_id.date"),
            Projections.computed(AGG_FIELD_CURRENCY, "$_id." + AGG_FIELD_CURRENCY),
            Projections.computed(AGG_FIELD_TOTAL, "$" + AGG_FIELD_TOTAL),
            Projections.computed("expenseCount", "$expenseCount")
        )),
        Aggregates.sort(Sorts.ascending("date", AGG_FIELD_CURRENCY))
    );
  }

  private static BigDecimal toBigDecimal(Object value) {
    return Optional.ofNullable(value)
        .map(Object::toString)
        .map(BigDecimal::new)
        .orElse(BigDecimal.ZERO);
  }

  private static boolean isNotBlank(String value) {
    return Objects.nonNull(value) && !value.isBlank();
  }

  private DailyMovementTotalsAggregation toDailyTotalsResponse(List<Document> documents) {
    Map<LocalDate, List<DailyMovementTotalsAggregation.CurrencyTotal>> grouped = documents.stream()
        .filter(Objects::nonNull)
        .filter(document -> isNotBlank(document.getString("date")))
        .filter(document -> isNotBlank(document.getString(AGG_FIELD_CURRENCY)))
        .collect(Collectors.groupingBy(
            document -> LocalDate.parse(document.getString("date")),
            java.util.TreeMap::new,
            Collectors.mapping(
                document -> new DailyMovementTotalsAggregation.CurrencyTotal(
                    document.getString(AGG_FIELD_CURRENCY),
                    toBigDecimal(document.get(AGG_FIELD_TOTAL)),
                    Optional.ofNullable(document.get("expenseCount"))
                        .map(Object::toString)
                        .map(Integer::parseInt)
                        .orElse(0)
                ),
                Collectors.toList()
            )
        ));

    List<DailyMovementTotalsAggregation.DailyTotal> days = grouped.entrySet().stream()
        .map(entry -> new DailyMovementTotalsAggregation.DailyTotal(entry.getKey(), entry.getValue()))
        .toList();
    return new DailyMovementTotalsAggregation(days);
  }
}
