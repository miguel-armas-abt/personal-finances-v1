package io.github.miguelarmasabt.personal.finances.commons.movements.repository;

import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.Updates;
import io.github.miguelarmasabt.commons.exceptions.OwnerIdRequiredException;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.criteria.MovementSearchCriteria;
import org.bson.conversions.Bson;
import org.bson.types.ObjectId;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

public final class MovementMongoFilters {

  private MovementMongoFilters() {
  }

  public static Bson searchFilter(MovementSearchCriteria criteria, CursorEncoder.Cursor cursor) {
    return mergeFilters(buildSearchFilter(criteria), buildCursorFilter(cursor));
  }

  public static Bson sortByDate() {
    return Sorts.descending("date", "_id");
  }

  public static Bson ownedMovement(String ownerId, ObjectId id) {
    validateOwnerId(ownerId);
    return Filters.and(Filters.eq("_id", id), Filters.eq("ownerId", ownerId));
  }

  public static Bson editableMovement(String ownerId, ObjectId id) {
    return Filters.and(ownedMovement(ownerId, id), Filters.eq("loanId", null));
  }

  public static void validateOwnerId(String ownerId) {
    if (Objects.isNull(ownerId) || ownerId.isBlank()) {
      throw new OwnerIdRequiredException();
    }
  }

  public static void setIfPresent(List<Bson> patches, String field, Object value) {
    if (Objects.nonNull(value)) {
      patches.add(Updates.set(field, value));
    }
  }

  private static Bson buildSearchFilter(MovementSearchCriteria criteria) {
    validateOwnerId(criteria.getOwnerId());

    List<Bson> filters = new ArrayList<>();
    filters.add(Filters.eq("ownerId", criteria.getOwnerId()));
    addEqualsFilter(filters, "detail.categoryId", criteria.getCategoryId());
    addEqualsFilter(filters, "currency", criteria.getCurrency());
    List<Bson> dateRange = new ArrayList<>();
    addDateRangeFilter(dateRange, criteria.getFrom(), criteria.getTo());
    if (!dateRange.isEmpty()) {
      filters.add(criteria.isIncludeUndated()
          ? Filters.or(Filters.and(dateRange), Filters.eq("date", null))
          : Filters.and(dateRange));
    }
    literalPattern(criteria.getRecipient())
        .ifPresent(pattern -> filters.add(Filters.regex("detail.recipient", pattern)));
    literalPattern(criteria.getText())
        .ifPresent(pattern -> filters.add(Filters.or(Filters.regex("detail.comments", pattern),
            Filters.regex("detail.recipient", pattern))));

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
      filters.add(Filters.gte("date", from));
    }

    if (Objects.nonNull(to)) {
      filters.add(Filters.lte("date", to));
    }
  }

  private static Optional<Pattern> literalPattern(String value) {
    return Optional.ofNullable(value)
        .map(String::strip)
        .filter(trimmed -> !trimmed.isEmpty())
        .map(trimmed -> Pattern.compile(Pattern.quote(trimmed), Pattern.CASE_INSENSITIVE));
  }

  private static Bson buildCursorFilter(CursorEncoder.Cursor cursor) {
    if (Objects.isNull(cursor)) {
      return null;
    }

    if (Objects.isNull(cursor.date())) {
      return Filters.and(Filters.eq("date", null), Filters.lt("_id", cursor.id()));
    }

    return Filters.or(
        Filters.eq("date", null),
        Filters.lt("date", cursor.date()),
        Filters.and(
            Filters.eq("date", cursor.date()),
            Filters.lt("_id", cursor.id())
        )
    );
  }

  private static Bson mergeFilters(Bson baseFilter, Bson additionalFilter) {
    if (Objects.isNull(additionalFilter)) {
      return baseFilter;
    }

    return Filters.and(baseFilter, additionalFilter);
  }

}
