package io.github.miguelarmasabt.personal.finances.expenses.categories.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

@Getter
@Setter
public class CategoryMatch {

  private static final String WEEKDAY = "MONDAY|TUESDAY|WEDNESDAY|THURSDAY|FRIDAY|SATURDAY|SUNDAY";
  private static final String AMOUNT_OPERATORS = "GREATER_THAN|LESS_THAN|EQUAL|BETWEEN";
  private static final String TIME_OPERATORS = "AFTER|BEFORE|BETWEEN";
  private static final String CLOCK = "^([01][0-9]|2[0-3]):[0-5][0-9]$";

  private List<@NotBlank @Pattern(regexp = WEEKDAY) String> days;

  @Valid
  private Amount amount;

  @Valid
  private Time time;

  public boolean hasValidBounds() {
    return (Objects.isNull(amount) || amount.hasValidBounds())
        && (Objects.isNull(time) || time.hasValidBounds())
        && Optional.ofNullable(days).orElseGet(List::of).stream()
            .allMatch(day -> Objects.nonNull(day) && day.matches(WEEKDAY));
  }

  public Stream<BigDecimal> monetaryThresholds() {
    return Stream.ofNullable(amount)
        .flatMap(condition -> Stream.of(condition.getValue(), condition.getUpperValue()))
        .filter(Objects::nonNull);
  }

  @Getter
  @Setter
  public static class Amount {
    @NotBlank
    @Pattern(regexp = AMOUNT_OPERATORS)
    private String operator;
    @NotNull
    @Positive
    private BigDecimal value;
    @Positive
    private BigDecimal upperValue;

    private boolean hasValidBounds() {
      if (Objects.isNull(operator) || !operator.matches(AMOUNT_OPERATORS) || Objects.isNull(value) || value.signum() <= 0) {
        return false;
      }
      return "BETWEEN".equals(operator)
          ? Objects.nonNull(upperValue) && upperValue.signum() > 0 && value.compareTo(upperValue) <= 0
          : Objects.isNull(upperValue);
    }
  }

  @Getter
  @Setter
  public static class Time {
    @NotBlank
    @Pattern(regexp = TIME_OPERATORS)
    private String operator;
    @NotBlank
    @Pattern(regexp = CLOCK)
    private String value;
    @Pattern(regexp = CLOCK)
    private String upperValue;

    private boolean hasValidBounds() {
      if (Objects.isNull(operator) || !operator.matches(TIME_OPERATORS) || Objects.isNull(value) || !value.matches(CLOCK)) {
        return false;
      }
      return "BETWEEN".equals(operator)
          ? Objects.nonNull(upperValue) && upperValue.matches(CLOCK) && !value.equals(upperValue)
          : Objects.isNull(upperValue);
    }
  }
}
