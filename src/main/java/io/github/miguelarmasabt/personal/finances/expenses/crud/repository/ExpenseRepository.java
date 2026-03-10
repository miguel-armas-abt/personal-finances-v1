package io.github.miguelarmasabt.personal.finances.expenses.crud.repository;

import com.mongodb.client.model.Accumulators;
import com.mongodb.client.model.Aggregates;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Projections;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.Updates;
import io.github.miguelarmasabt.commons.exceptions.OwnerIdRequiredException;
import io.github.miguelarmasabt.commons.utils.DateUtil;
import io.github.miguelarmasabt.commons.utils.MongoDbUtil;
import io.github.miguelarmasabt.personal.finances.expenses.crud.exceptions.ExpenseNotFoundException;
import io.github.miguelarmasabt.personal.finances.expenses.crud.exceptions.InvalidExpenseDateRangeException;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.aggregation.CategoryTotalAggregation;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.aggregation.DailyExpenseTotalsAggregation;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.criteria.ExpenseSearchCriteria;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.entity.ExpenseEntity;
import io.github.miguelarmasabt.personal.finances.expenses.crud.utils.CursorEncoder;
import io.quarkus.mongodb.panache.common.reactive.Panache;
import io.quarkus.mongodb.panache.reactive.ReactivePanacheMongoRepository;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.bson.types.ObjectId;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@ApplicationScoped
public class ExpenseRepository implements ReactivePanacheMongoRepository<ExpenseEntity> {

  private static final String FIELD_ID = "_id";
  private static final String FIELD_OWNER_ID = "ownerId";
  private static final String FIELD_DATE = "date";
  private static final String FIELD_AMOUNT = "amount";
  private static final String FIELD_CURRENCY = "currency";
  private static final String FIELD_GMAIL_MESSAGE_ID = "gmailMessageId";
  private static final String FIELD_DETAIL_CATEGORY = "detail.category";
  private static final String FIELD_DETAIL_CATEGORY_ID = "detail.categoryId";
  private static final String FIELD_DETAIL_RECIPIENT = "detail.recipient";

  private static final String AGG_FIELD_CATEGORY_ID = "categoryId";
  private static final String AGG_FIELD_CURRENCY = "currency";
  private static final String AGG_FIELD_TOTAL = "total";

  public Uni<Long> renameCategory(String ownerId, String categoryId, String newName) {
    validateOwnerId(ownerId);
    Bson filter = Filters.and(Filters.eq(FIELD_OWNER_ID, ownerId), Filters.eq(FIELD_DETAIL_CATEGORY_ID, categoryId));
    return update(Updates.set(FIELD_DETAIL_CATEGORY, newName)).where(filter);
  }

  public Uni<Long> updateAssignedCategory(String ownerId, ObjectId expenseId, String categoryId, String category) {
    validateOwnerId(ownerId);
    Bson filter = Filters.and(Filters.eq(FIELD_ID, expenseId), Filters.eq(FIELD_OWNER_ID, ownerId));
    Bson changes = Updates.combine(Updates.set(FIELD_DETAIL_CATEGORY_ID, categoryId),
        Updates.set(FIELD_DETAIL_CATEGORY, category));
    return update(changes).where(filter);
  }

  private static Bson buildSearchFilter(ExpenseSearchCriteria criteria) {
    validateOwnerId(criteria.getOwnerId());

    List<Bson> filters = new ArrayList<>();
    filters.add(Filters.eq(FIELD_OWNER_ID, criteria.getOwnerId()));

    addEqualsFilter(filters, FIELD_DETAIL_CATEGORY_ID, criteria.getCategoryId());
    addEqualsFilter(filters, FIELD_CURRENCY, criteria.getCurrency());
    List<Bson> dateRange = new ArrayList<>();
    addDateRangeFilter(dateRange, criteria.getFrom(), criteria.getTo());
    if (!dateRange.isEmpty()) {
      filters.add(criteria.isIncludeUndated()
          ? Filters.or(Filters.and(dateRange), Filters.eq(FIELD_DATE, null))
          : Filters.and(dateRange));
    }
    addRecipientFilter(filters, criteria.getRecipient());

    return Filters.and(filters);
  }

  private static void addEqualsFilter(List<Bson> filters, String field, String value) {
    Optional.ofNullable(value)
        .map(String::trim)
        .filter(trimmed -> !trimmed.isBlank())
        .ifPresent(trimmed -> filters.add(Filters.eq(field, trimmed)));
  }

  private static void addDateRangeFilter(List<Bson> filters, Instant from, Instant to) {
    if (Objects.nonNull(from)) {
      filters.add(Filters.gte(FIELD_DATE, from));
    }

    if (Objects.nonNull(to)) {
      filters.add(Filters.lte(FIELD_DATE, to));
    }
  }

  private static void addRecipientFilter(List<Bson> filters, String recipient) {
    Optional.ofNullable(recipient)
        .map(String::trim)
        .filter(trimmed -> !trimmed.isBlank())
        .map(trimmed -> Pattern.compile(Pattern.quote(trimmed), Pattern.CASE_INSENSITIVE))
        .ifPresent(pattern -> filters.add(Filters.regex(FIELD_DETAIL_RECIPIENT, pattern)));
  }

  private static Bson buildCursorFilter(CursorEncoder.Cursor cursor) {
    if (Objects.isNull(cursor)) {
      return null;
    }

    if (Objects.isNull(cursor.date())) {
      return Filters.and(Filters.eq(FIELD_DATE, null), Filters.lt(FIELD_ID, cursor.id()));
    }

    return Filters.or(
        Filters.eq(FIELD_DATE, null),
        Filters.lt(FIELD_DATE, cursor.date()),
        Filters.and(
            Filters.eq(FIELD_DATE, cursor.date()),
            Filters.lt(FIELD_ID, cursor.id())
        )
    );
  }

  private static Bson mergeFilters(Bson baseFilter, Bson additionalFilter) {
    if (Objects.isNull(additionalFilter)) {
      return baseFilter;
    }

    return Filters.and(baseFilter, additionalFilter);
  }

  private static List<Bson> buildCategoryTotalsPipeline(String ownerId, Set<String> categoryIds,
                                                        Instant from, Instant to) {
    return List.of(
        Aggregates.match(Filters.and(
            Filters.eq(FIELD_OWNER_ID, ownerId),
            Filters.gte(FIELD_DATE, from),
            Filters.lt(FIELD_DATE, to),
            Filters.in(FIELD_DETAIL_CATEGORY_ID, categoryIds),
            Filters.ne(FIELD_CURRENCY, null),
            Filters.ne(FIELD_CURRENCY, "")
        )),
        Aggregates.group(
            new Document()
                .append(AGG_FIELD_CATEGORY_ID, "$" + FIELD_DETAIL_CATEGORY_ID)
                .append(AGG_FIELD_CURRENCY, "$" + FIELD_CURRENCY),
            Accumulators.sum(AGG_FIELD_TOTAL, "$" + FIELD_AMOUNT)
        ),
        Aggregates.project(Projections.fields(
            Projections.excludeId(),
            Projections.computed(AGG_FIELD_CATEGORY_ID, "$_id." + AGG_FIELD_CATEGORY_ID),
            Projections.computed(AGG_FIELD_CURRENCY, "$_id." + AGG_FIELD_CURRENCY),
            Projections.computed(AGG_FIELD_TOTAL, "$" + AGG_FIELD_TOTAL)
        )),
        Aggregates.sort(Sorts.ascending(AGG_FIELD_CATEGORY_ID, AGG_FIELD_CURRENCY))
    );
  }

  private static List<Bson> buildDailyTotalsPipeline(String ownerId, Instant from, Instant to,
                                                     List<String> knownCurrencies) {
    if (Objects.isNull(knownCurrencies) || knownCurrencies.isEmpty()) {
      return List.of(Aggregates.match(Filters.eq(FIELD_OWNER_ID, "__no_enabled_currency__")));
    }
    Document dateInLima = new Document("$dateToString", new Document("format", "%Y-%m-%d")
        .append("date", "$" + FIELD_DATE)
        .append("timezone", DateUtil.LIMA_ZONE_ID.getId()));

    return List.of(
        Aggregates.match(Filters.and(
            Filters.eq(FIELD_OWNER_ID, ownerId),
            Filters.gte(FIELD_DATE, from),
            Filters.lte(FIELD_DATE, to),
            Filters.gt(FIELD_AMOUNT, BigDecimal.ZERO),
            Filters.in(FIELD_CURRENCY, knownCurrencies)
        )),
        Aggregates.group(
            new Document("date", dateInLima)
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

  private static void validateOwnerId(String ownerId) {
    if (isBlank(ownerId)) {
      throw new OwnerIdRequiredException();
    }
  }

  private static boolean isBlank(String value) {
    return Objects.isNull(value) || value.isBlank();
  }

  private static boolean isNotBlank(String value) {
    return !isBlank(value);
  }

  private static Document buildSortByDateDocument() {
    return toDocument(Sorts.orderBy(
        Sorts.descending(FIELD_DATE),
        Sorts.descending(FIELD_ID)
    ));
  }

  private static Document toDocument(Bson bson) {
    return Document.parse(bson.toBsonDocument().toJson());
  }

  public Uni<String> save(ExpenseEntity expense) {
    return persist(expense)
        .map(ExpenseEntity::getId)
        .map(ObjectId::toString);
  }

  public Uni<Void> saveAll(List<ExpenseEntity> expenses) {
    if (Objects.isNull(expenses) || expenses.isEmpty()) {
      return Uni.createFrom().voidItem();
    }

    return persist(expenses);
  }

  public Uni<Set<String>> existsGmailMessages(String ownerId, List<String> gmailMessageIds) {
    validateOwnerId(ownerId);

    if (gmailMessageIds.isEmpty()) {
      return Uni.createFrom().item(Set.of());
    }

    Bson filter = Filters.and(
        Filters.eq(FIELD_OWNER_ID, ownerId),
        Filters.in(FIELD_GMAIL_MESSAGE_ID, gmailMessageIds)
    );

    return find(toDocument(filter))
        .stream()
        .map(ExpenseEntity::getGmailMessageId)
        .filter(Objects::nonNull)
        .collect().asList()
        .map(Set::copyOf);
  }

  public Uni<ExpenseEntity> findByIdForUser(String ownerId, String expenseId) {
    validateOwnerId(ownerId);
    return MongoDbUtil.validateAndGetObjectId(expenseId)
        .flatMap(id -> find(toDocument(Filters.and(Filters.eq(FIELD_ID, id),
            Filters.eq(FIELD_OWNER_ID, ownerId)))).<ExpenseEntity>firstResult())
        .onItem().ifNull().failWith(() -> new ExpenseNotFoundException(expenseId));
  }

  public Uni<Void> updateById(String expenseId, ExpenseEntity expense) {
    return MongoDbUtil.validateAndGetObjectId(expenseId)
        .flatMap(id -> {
          validateOwnerId(expense.getOwnerId());
          Bson filter = Filters.and(Filters.eq(FIELD_ID, id), Filters.eq(FIELD_OWNER_ID, expense.getOwnerId()));
          List<Bson> changes = expenseChanges(expense);
          if (changes.isEmpty()) {
            return findByIdForUser(expense.getOwnerId(), expenseId).replaceWithVoid();
          }
          var collection = mongoCollection();
          var session = Panache.getCurrentSession();
          Bson patch = Updates.combine(changes);
          var result = Objects.isNull(session)
              ? collection.updateOne(filter, patch) : collection.updateOne(session, filter, patch);
          return result.flatMap(updated -> updated.getMatchedCount() == 0
              ? Uni.createFrom().failure(new ExpenseNotFoundException(expenseId))
              : Uni.createFrom().voidItem());
        });
  }

  public Uni<Void> deleteByIdForUser(String ownerId, String expenseId) {
    validateOwnerId(ownerId);
    return MongoDbUtil.validateAndGetObjectId(expenseId)
        .flatMap(id -> delete(Filters.and(Filters.eq(FIELD_ID, id), Filters.eq(FIELD_OWNER_ID, ownerId))))
        .flatMap(deleted -> deleted == 0
            ? Uni.createFrom().failure(new ExpenseNotFoundException(expenseId))
            : Uni.createFrom().voidItem());
  }

  public Multi<ExpenseEntity> search(ExpenseSearchCriteria criteria) {
    return find(
        toDocument(buildSearchFilter(criteria)),
        buildSortByDateDocument()
    ).stream();
  }

  public Multi<ExpenseEntity> searchBySortPagination(ExpenseSearchCriteria criteria,
                                                     int limit,
                                                     CursorEncoder.Cursor cursor) {
    Bson filter = mergeFilters(
        buildSearchFilter(criteria),
        buildCursorFilter(cursor));

    return find(toDocument(filter), buildSortByDateDocument())
        .page(0, limit + 1)
        .stream();
  }

  public Uni<CategoryTotalAggregation> getTotalsByCategory(String ownerId, Set<String> categoryIds,
                                                           Instant from, Instant to) {
    validateOwnerId(ownerId);
    if (categoryIds.isEmpty()) {
      return Uni.createFrom().item(new CategoryTotalAggregation(List.of()));
    }

    var collection = mongoCollection();
    var session = Panache.getCurrentSession();
    var pipeline = buildCategoryTotalsPipeline(ownerId, categoryIds, from, to);
    var totals = Objects.isNull(session) ? collection.aggregate(pipeline, Document.class)
        : collection.aggregate(session, pipeline, Document.class);
    return totals.collect().asList().map(this::toCategoryTotalsResponse);
  }

  public Uni<DailyExpenseTotalsAggregation> getDailyTotals(String ownerId, Instant from, Instant to,
                                                           List<String> knownCurrencies) {
    validateOwnerId(ownerId);
    if (Objects.isNull(from) || Objects.isNull(to) || from.isAfter(to)) {
      throw new InvalidExpenseDateRangeException();
    }

    return mongoCollection()
        .aggregate(buildDailyTotalsPipeline(ownerId, from, to, knownCurrencies), Document.class)
        .collect().asList()
        .map(this::toDailyTotalsResponse);
  }

  private static List<Bson> expenseChanges(ExpenseEntity source) {
    List<Bson> changes = new ArrayList<>();
    setIfPresent(changes, FIELD_DATE, source.getDate());
    setIfPresent(changes, FIELD_CURRENCY, source.getCurrency());
    setIfPresent(changes, FIELD_AMOUNT, source.getAmount());
    ExpenseEntity.ExpenseDetail detail = source.getDetail();
    if (Objects.nonNull(detail)) {
      setIfPresent(changes, FIELD_DETAIL_CATEGORY, detail.getCategory());
      setIfPresent(changes, FIELD_DETAIL_CATEGORY_ID, detail.getCategoryId());
      setIfPresent(changes, FIELD_DETAIL_RECIPIENT, detail.getRecipient());
      setIfPresent(changes, "detail.comments", detail.getComments());
    }
    return changes;
  }

  private static void setIfPresent(List<Bson> changes, String field, Object value) {
    if (Objects.nonNull(value)) {
      changes.add(Updates.set(field, value));
    }
  }

  private CategoryTotalAggregation toCategoryTotalsResponse(List<Document> documents) {
    Map<String, List<CategoryTotalAggregation.CurrencyTotal>> grouped = documents.stream()
        .filter(Objects::nonNull)
        .filter(document -> isNotBlank(document.getString(AGG_FIELD_CATEGORY_ID)))
        .filter(document -> isNotBlank(document.getString(AGG_FIELD_CURRENCY)))
        .collect(Collectors.groupingBy(
            document -> document.getString(AGG_FIELD_CATEGORY_ID),
            Collectors.mapping(
                document -> new CategoryTotalAggregation.CurrencyTotal(
                    document.getString(AGG_FIELD_CURRENCY),
                    toBigDecimal(document.get(AGG_FIELD_TOTAL))
                ),
                Collectors.toList()
            )
        ));

    List<CategoryTotalAggregation.ExpenseCategory> categories = grouped.entrySet().stream()
        .map(entry -> new CategoryTotalAggregation.ExpenseCategory(
            entry.getKey(), entry.getValue()))
        .toList();

    return new CategoryTotalAggregation(categories);
  }

  private DailyExpenseTotalsAggregation toDailyTotalsResponse(List<Document> documents) {
    Map<LocalDate, List<DailyExpenseTotalsAggregation.CurrencyTotal>> grouped = documents.stream()
        .filter(Objects::nonNull)
        .filter(document -> isNotBlank(document.getString("date")))
        .filter(document -> isNotBlank(document.getString(AGG_FIELD_CURRENCY)))
        .collect(Collectors.groupingBy(
            document -> LocalDate.parse(document.getString("date")),
            java.util.TreeMap::new,
            Collectors.mapping(
                document -> new DailyExpenseTotalsAggregation.CurrencyTotal(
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

    List<DailyExpenseTotalsAggregation.DailyTotal> days = grouped.entrySet().stream()
        .map(entry -> new DailyExpenseTotalsAggregation.DailyTotal(entry.getKey(), entry.getValue()))
        .toList();
    return new DailyExpenseTotalsAggregation(days);
  }
}
