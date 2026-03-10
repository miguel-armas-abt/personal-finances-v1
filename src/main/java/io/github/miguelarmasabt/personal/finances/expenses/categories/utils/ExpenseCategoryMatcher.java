package io.github.miguelarmasabt.personal.finances.expenses.categories.utils;

import io.github.miguelarmasabt.personal.finances.expenses.categories.enums.CategoryPattern;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.AssignableExpenseCategories;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryAmountMatch;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryCurrency;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryMatch;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryRecipientPatternResponse;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryResponse;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryTimeMatch;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class ExpenseCategoryMatcher {

  private static final int UNMATCHED_RECIPIENT = -1;
  private static final int NO_RECIPIENT_SCORE = 0;

  public static boolean hasConditions(ExpenseCategoryResponse category) {
    return recipientTerms(category, CategoryPattern.CONTAINS).findAny().isPresent()
        || recipientTerms(category, CategoryPattern.NOT_CONTAINS).findAny().isPresent()
        || countConditions(category.getMatching()) > 0;
  }

  public static Optional<String> resolveCategory(String recipient, BigDecimal amount, String currency, Instant date,
                                                 AssignableExpenseCategories settings) {
    return resolveCategoryIdentity(recipient, amount, currency, date, settings)
        .map(category -> CategoryName.normalize(category.getName()));
  }

  public static Optional<ExpenseCategoryResponse> resolveCategoryIdentity(String recipient, BigDecimal amount,
                                                                          String currency, Instant date,
                                                                          AssignableExpenseCategories settings) {
    String normalizedRecipient = RecipientNormalizer.normalize(recipient);
    return settings.categories().stream()
        .filter(Objects::nonNull)
        .filter(ExpenseCategoryMatcher::hasConditions)
        .filter(category -> matchesExclusions(
            recipientTerms(category, CategoryPattern.NOT_CONTAINS).toList(), normalizedRecipient))
        .filter(category -> matchesAdditional(category.getMatching(), amount,
            currency, Optional.ofNullable(category.getCurrency())
                .map(ExpenseCategoryCurrency::getCode)
                .orElse(settings.currency()), date, settings.timeZone()))
        .map(category -> new Candidate(category, recipientScore(normalizedRecipient, category),
            countConditions(category.getMatching())
                + (recipientTerms(category, CategoryPattern.NOT_CONTAINS).findAny().isPresent() ? 1 : 0)))
        .filter(candidate -> candidate.recipientScore() != UNMATCHED_RECIPIENT)
        .max(Comparator.comparingInt(Candidate::recipientScore).thenComparingInt(Candidate::additionalConditions))
        .map(Candidate::category);
  }

  private static int recipientScore(String recipient, ExpenseCategoryResponse category) {
    List<String> terms = recipientTerms(category, CategoryPattern.CONTAINS).toList();
    if (terms.isEmpty()) {
      return NO_RECIPIENT_SCORE;
    }
    return terms.stream()
        .filter(term -> StringUtils.containsIgnoreCase(recipient, term))
        .mapToInt(String::length)
        .max()
        .orElse(UNMATCHED_RECIPIENT);
  }

  private static Stream<String> recipientTerms(ExpenseCategoryResponse category, CategoryPattern operator) {
    return conditionsOrEmpty(category.getRecipientPatterns()).stream()
        .filter(Objects::nonNull)
        .filter(pattern -> operator.name().equalsIgnoreCase(pattern.getCode()))
        .map(ExpenseCategoryRecipientPatternResponse::getValue)
        .map(RecipientNormalizer::normalize)
        .filter(StringUtils::isNotBlank);
  }

  private static boolean matchesAdditional(ExpenseCategoryMatch matching, BigDecimal amount,
                                           String currency, String ruleCurrency, Instant date, ZoneId timeZone) {
    return Objects.isNull(matching)
        || (matchesAmount(matching.getAmount(), amount, currency, ruleCurrency)
            && matchesSchedule(conditionsOrEmpty(matching.getDays()), matching.getTime(), date, timeZone));
  }

  private static boolean matchesExclusions(Collection<String> exclusions, String recipient) {
    return exclusions.isEmpty() || (StringUtils.isNotBlank(recipient)
        && exclusions.stream()
            .noneMatch(term -> StringUtils.containsIgnoreCase(recipient, term)));
  }

  private static boolean matchesSchedule(Collection<String> days, ExpenseCategoryTimeMatch time, Instant date, ZoneId timeZone) {
    if (days.isEmpty() && Objects.isNull(time)) {
      return true;
    }
    if (Objects.isNull(date)) {
      return false;
    }

    ZonedDateTime localDate = date.atZone(timeZone);
    return (days.isEmpty() || days.contains(localDate.getDayOfWeek().name()))
        && matchesTime(time, localDate.toLocalTime().truncatedTo(ChronoUnit.MINUTES));
  }

  private static boolean matchesAmount(ExpenseCategoryAmountMatch condition, BigDecimal amount,
                                       String currency, String ruleCurrency) {
    if (Objects.isNull(condition)) {
      return true;
    }
    if (Objects.isNull(amount) || amount.signum() <= 0
        || Objects.isNull(currency) || !currency.equalsIgnoreCase(ruleCurrency)) {
      return false;
    }

    int lowerComparison = amount.compareTo(new BigDecimal(condition.getValue()));
    return switch (condition.getOperator()) {
      case "GREATER_THAN" -> lowerComparison > 0;
      case "LESS_THAN" -> lowerComparison < 0;
      case "EQUAL" -> lowerComparison == 0;
      case "BETWEEN" -> lowerComparison >= 0 && amount.compareTo(new BigDecimal(condition.getUpperValue())) <= 0;
      default -> false;
    };
  }

  private static boolean matchesTime(ExpenseCategoryTimeMatch condition, LocalTime time) {
    if (Objects.isNull(condition)) {
      return true;
    }

    LocalTime lower = LocalTime.parse(condition.getValue());
    return switch (condition.getOperator()) {
      case "AFTER" -> time.isAfter(lower);
      case "BEFORE" -> time.isBefore(lower);
      case "BETWEEN" -> between(time, lower, LocalTime.parse(condition.getUpperValue()));
      default -> false;
    };
  }

  private static boolean between(LocalTime time, LocalTime lower, LocalTime upper) {
    return lower.isAfter(upper)
        ? !time.isBefore(lower) || !time.isAfter(upper)
        : !time.isBefore(lower) && !time.isAfter(upper);
  }

  private static int countConditions(ExpenseCategoryMatch matching) {
    if (Objects.isNull(matching)) {
      return 0;
    }
    return (Objects.isNull(matching.getAmount()) ? 0 : 1)
        + (Objects.isNull(matching.getTime()) ? 0 : 1)
        + (conditionsOrEmpty(matching.getDays()).isEmpty() ? 0 : 1);
  }

  private static <T> Collection<T> conditionsOrEmpty(Collection<T> conditions) {
    return Optional.ofNullable(conditions).orElseGet(List::of);
  }

  private record Candidate(ExpenseCategoryResponse category, int recipientScore, int additionalConditions) {
  }
}
