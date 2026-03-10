package io.github.miguelarmasabt.commons.utils;

import io.github.miguelarmasabt.commons.constants.Regex;
import io.github.miguelarmasabt.commons.exceptions.InvalidDateException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class DateUtil {

  public static final ZoneId LIMA_ZONE_ID = ZoneId.of("America/Lima");

  public static final DateTimeFormatter BASIC_DATE_FORMATTER = DateTimeFormatter.ofPattern("dd-MM-yyyy");
  public static final DateTimeFormatter GMAIL_DATE_FORMATTER = DateTimeFormatter.ofPattern("uuuu/MM/dd")
      .withResolverStyle(ResolverStyle.STRICT);

  public static Instant toInstantAtTime(String date) {
    try {
      return Instant.parse(normalize(date));
    } catch (DateTimeParseException exception) {
      throw new InvalidDateException(date);
    }
  }

  /**
   * @return text in the format "yyyy/MM/dd".
   */
  public static String toGmailDate(Instant instant) {
    return instant
        .atZone(ZoneOffset.UTC)
        .toLocalDate()
        .format(GMAIL_DATE_FORMATTER);
  }

  /**
   * @param date is in "yyyy/MM/dd" format.
   */
  public static void validateGmailDateYyyyMmDd(String date) {
    if (Objects.isNull(date) || !Pattern.matches(Regex.GMAIL_DATE_YYYY_MM_DD, date)) {
      throw new InvalidDateException(date);
    }
    try {
      LocalDate.parse(date, GMAIL_DATE_FORMATTER);
    } catch (DateTimeParseException exception) {
      throw new InvalidDateException(date);
    }
  }

  public static Instant firstDayOfCurrentMonth() {
    return LocalDate.now(DateUtil.LIMA_ZONE_ID)
        .withDayOfMonth(1)
        .atStartOfDay(DateUtil.LIMA_ZONE_ID)
        .toInstant();
  }

  public static Instant firstDayOfNextMonth() {
    return LocalDate.now(DateUtil.LIMA_ZONE_ID)
        .plusMonths(1)
        .withDayOfMonth(1)
        .atStartOfDay(DateUtil.LIMA_ZONE_ID)
        .toInstant();
  }

  private static String normalize(String value) {
    return Optional.ofNullable(value)
        .map(String::trim)
        .filter(v -> !v.isBlank())
        .orElseThrow(() -> new InvalidDateException(value));
  }
}