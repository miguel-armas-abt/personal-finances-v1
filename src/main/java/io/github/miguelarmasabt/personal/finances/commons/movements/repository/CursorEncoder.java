package io.github.miguelarmasabt.personal.finances.commons.movements.repository;

import io.github.miguelarmasabt.constants.Strings;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.bson.types.ObjectId;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Objects;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class CursorEncoder {

  private static final String SEPARATOR = "|";

  public static String encode(Instant date, ObjectId id) {
    String raw = (Objects.isNull(date) ? Strings.EMPTY : date.toString()) + SEPARATOR + id.toHexString();
    return Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
  }

  public static Cursor decode(String cursor) {
    String decoded = new String(Base64.getDecoder().decode(cursor), StandardCharsets.UTF_8);
    String[] parts = decoded.split("\\|");

    Instant date = parts[0].isEmpty() ? null : Instant.parse(parts[0]);
    ObjectId id = new ObjectId(parts[1]);
    return new Cursor(date, id);
  }

  public record Cursor(Instant date, ObjectId id) {
  }
}