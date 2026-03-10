package io.github.miguelarmasabt.personal.finances.expenses.crud.repository;

import com.mongodb.client.model.Accumulators;
import com.mongodb.client.model.Aggregates;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Projections;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.Updates;
import com.mongodb.client.result.UpdateResult;
import com.mongodb.reactivestreams.client.ClientSession;
import io.quarkus.mongodb.reactive.ReactiveMongoCollection;
import io.github.miguelarmasabt.commons.exceptions.OwnerIdRequiredException;
import io.github.miguelarmasabt.commons.utils.MongoDbUtil;
import io.github.miguelarmasabt.personal.finances.commons.movements.exceptions.InvalidMovementDateRangeException;
import io.github.miguelarmasabt.personal.finances.commons.movements.exceptions.MovementNotFoundException;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.aggregation.CategoryTotalAggregation;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.criteria.MovementSearchCriteria;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import io.github.miguelarmasabt.personal.finances.commons.movements.repository.MovementMongoFilters;
import io.github.miguelarmasabt.personal.finances.commons.movements.sync.repository.GmailReceiptClaims;
import lombok.RequiredArgsConstructor;

@ApplicationScoped
@RequiredArgsConstructor
public class ExpenseRepository implements ReactivePanacheMongoRepository<ExpenseEntity> {

  private final GmailReceiptClaims claims;

  private static final String FIELD_ID = "_id";
  private static final String FIELD_OWNER_ID = "ownerId";
  private static final String FIELD_DATE = "date";
  private static final String FIELD_AMOUNT = "amount";
  private static final String FIELD_LOAN_ID = "loanId";
  private static final String FIELD_CURRENCY = "currency";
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
    Bson filter = Filters.and(Filters.eq(FIELD_ID, expenseId), Filters.eq(FIELD_OWNER_ID, ownerId),
        Filters.eq(FIELD_LOAN_ID, null));
    Bson changes = Updates.combine(Updates.set(FIELD_DETAIL_CATEGORY_ID, categoryId),
        Updates.set(FIELD_DETAIL_CATEGORY, category));
    return update(changes).where(filter);
  }

  private static List<Bson> buildCategoryTotalsPipeline(String ownerId, Set<String> categoryIds,
                                                        Instant from, Instant to) {
    return List.of(
        Aggregates.match(Filters.and(
            Filters.eq(FIELD_OWNER_ID, ownerId),
            Filters.gte(FIELD_DATE, from),
            Filters.lt(FIELD_DATE, to),
            Filters.in(FIELD_DETAIL_CATEGORY_ID, categoryIds),
            Filters.eq(FIELD_LOAN_ID, null),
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

  public Uni<List<AnalysisTotal>> getAnalysisTotals(String ownerId, Instant from, Instant to,
      Set<String> knownCurrencies) {
    validateOwnerId(ownerId);
    if (from == null || to == null || from.isAfter(to)) {
      return Uni.createFrom().failure(new InvalidMovementDateRangeException());
    }
    if (knownCurrencies.isEmpty()) {
      return Uni.createFrom().item(List.of());
    }
    Document categoryId = new Document("$ifNull", List.of("$" + FIELD_DETAIL_CATEGORY_ID, ""));
    Document categoryName = new Document("$trim", new Document("input",
        new Document("$ifNull", List.of("$" + FIELD_DETAIL_CATEGORY, ""))));
    Document group = new Document(AGG_FIELD_CURRENCY, "$" + FIELD_CURRENCY)
        .append(AGG_FIELD_CATEGORY_ID, categoryId)
        .append("uncataloguedName", new Document("$cond", List.of(
            new Document("$eq", List.of(categoryId, "")), categoryName, "")));
    List<Bson> pipeline = List.of(
        Aggregates.match(Filters.and(
            Filters.eq(FIELD_OWNER_ID, ownerId), Filters.gte(FIELD_DATE, from), Filters.lte(FIELD_DATE, to),
            Filters.in(FIELD_CURRENCY, knownCurrencies), Filters.gt(FIELD_AMOUNT, BigDecimal.ZERO))),
        Aggregates.group(group, Accumulators.sum(AGG_FIELD_TOTAL, "$" + FIELD_AMOUNT),
            Accumulators.max("categoryName", categoryName)));
    return mongoCollection().withDocumentClass(Document.class).aggregate(pipeline)
        .map(total -> {
          Document key = total.get("_id", Document.class);
          return new AnalysisTotal(key.getString(AGG_FIELD_CURRENCY), key.getString(AGG_FIELD_CATEGORY_ID),
              total.getString("categoryName"), toBigDecimal(total.get(AGG_FIELD_TOTAL)));
        })
        .collect().asList();
  }

  public record AnalysisTotal(String currency, String categoryId, String categoryName, BigDecimal amount) {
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

  public Uni<String> save(ExpenseEntity expense) {
    return persist(expense).map(ExpenseEntity::getId).map(ObjectId::toHexString);
  }

  public Uni<Void> saveImported(List<ExpenseEntity> expenses) {
    return Multi.createFrom().iterable(expenses)
        .onItem().transformToUniAndConcatenate(expense ->
            claims.persistWithClaim(expense.getOwnerId(), expense.getGmailMessageId(), () -> persist(expense)))
        .collect().last().replaceWithVoid();
  }

  public Uni<ExpenseEntity> findByIdForUser(String ownerId, String expenseId) {
    validateOwnerId(ownerId);
    return MongoDbUtil.validateAndGetObjectId(expenseId)
        .flatMap(id -> find(MovementMongoFilters.ownedMovement(ownerId, id)).<ExpenseEntity>firstResult())
        .onItem().ifNull().failWith(() -> new MovementNotFoundException(expenseId));
  }

  public Uni<Void> updateById(String expenseId, ExpenseEntity expense) {
    return MongoDbUtil.validateAndGetObjectId(expenseId)
        .flatMap(id -> {
          Bson filter = MovementMongoFilters.editableMovement(expense.getOwnerId(), id);
          List<Bson> changes = expenseChanges(expense);
          if (changes.isEmpty()) {
            return findByIdForUser(expense.getOwnerId(), expenseId).replaceWithVoid();
          }
          Bson patch = Updates.combine(changes);
          ReactiveMongoCollection<ExpenseEntity> collection = mongoCollection();
          ClientSession session = Panache.getCurrentSession();
          Uni<UpdateResult> result = Objects.isNull(session) ? collection.updateOne(filter, patch)
              : collection.updateOne(session, filter, patch);
          return result.flatMap(updated -> updated.getMatchedCount() == 0
              ? Uni.createFrom().failure(new MovementNotFoundException(expenseId))
              : Uni.createFrom().voidItem());
        });
  }

  public Uni<Void> deleteByIdForUser(String ownerId, String expenseId) {
    return MongoDbUtil.validateAndGetObjectId(expenseId)
        .flatMap(id -> delete(MovementMongoFilters.editableMovement(ownerId, id)))
        .flatMap(deleted -> deleted == 0
            ? Uni.createFrom().failure(new MovementNotFoundException(expenseId))
            : Uni.createFrom().voidItem());
  }

  public Multi<ExpenseEntity> search(MovementSearchCriteria criteria) {
    return find(MovementMongoFilters.searchFilter(criteria, null), MovementMongoFilters.sortByDate()).stream();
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

  private static List<Bson> expenseChanges(ExpenseEntity source) {
    List<Bson> changes = new ArrayList<>();
    setIfPresent(changes, FIELD_DATE, source.getDate());
    setIfPresent(changes, FIELD_CURRENCY, source.getCurrency());
    setIfPresent(changes, FIELD_AMOUNT, source.getAmount());
    ExpenseEntity.Detail detail = source.getDetail();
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

}
