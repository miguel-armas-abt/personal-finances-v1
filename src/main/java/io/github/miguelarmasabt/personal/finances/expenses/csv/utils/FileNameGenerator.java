package io.github.miguelarmasabt.personal.finances.expenses.csv.utils;

import io.github.miguelarmasabt.commons.utils.DateUtil;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.ZoneOffset;
import java.time.ZonedDateTime;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class FileNameGenerator {

  private static final String FILE_PREFIX = "expenses";
  private static final String FILE_EXTENSION = ".csv";

  public static String generateFileName() {
    String timestamp = ZonedDateTime.now(ZoneOffset.UTC).format(DateUtil.BASIC_DATE_FORMATTER);
    return FILE_PREFIX + "-" + timestamp + FILE_EXTENSION;
  }
}
