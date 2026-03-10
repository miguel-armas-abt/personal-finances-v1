package io.github.miguelarmasabt.personal.finances.expenses.categories.utils;

import io.github.miguelarmasabt.constants.Strings;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class CategoryName {

  private static final Pattern EDGE_WHITESPACE = Pattern.compile("^[\\s\\uFEFF]+|[\\s\\uFEFF]+$",
      Pattern.UNICODE_CHARACTER_CLASS);

  public static String normalize(String name) {
    if (Objects.isNull(name)) {
      return null;
    }
    String trimmed = EDGE_WHITESPACE.matcher(name).replaceAll(Strings.EMPTY);
    String canonical = Normalizer.normalize(trimmed, Normalizer.Form.NFC);
    return Normalizer.normalize(canonical.toUpperCase(Locale.ROOT), Normalizer.Form.NFC);
  }
}
