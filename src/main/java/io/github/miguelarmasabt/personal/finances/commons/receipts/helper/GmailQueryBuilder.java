package io.github.miguelarmasabt.personal.finances.commons.receipts.helper;

import io.github.miguelarmasabt.commons.utils.DateUtil;
import io.github.miguelarmasabt.constants.Strings;
import io.github.miguelarmasabt.personal.finances.commons.receipts.repository.entity.BankReceiptTemplateEntity;
import io.github.miguelarmasabt.personal.finances.commons.receipts.repository.entity.BankReceiptTemplateEntity.Gmail;
import jakarta.enterprise.context.ApplicationScoped;
import org.apache.commons.lang3.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.StringJoiner;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@ApplicationScoped
public class GmailQueryBuilder {

  public String buildBankReceiptQuerySince(List<BankReceiptTemplateEntity> templates, Instant checkpoint) {
    List<String> clauses = receiptConditions(templates).toList();
    if (clauses.isEmpty()) {
      return Strings.EMPTY;
    }
    return "{" + String.join(" ", clauses) + "} after:" + (checkpoint.getEpochSecond() - 1);
  }

  public String buildBankReceiptQuery(List<BankReceiptTemplateEntity> templates,
                                      String afterDate, String beforeDate, String containsText) {
    String conditions = receiptConditions(templates).collect(Collectors.joining(" OR "));

    StringJoiner query = new StringJoiner(Strings.SPACE);
    if (!conditions.isEmpty()) {
      query.add("(" + conditions + ")");
    }
    addDate(query, "after", afterDate);
    addDate(query, "before", beforeDate);
    if (StringUtils.isNotBlank(containsText)) {
      query.add(quote(containsText.strip()));
    }
    return query.toString();
  }

  private Stream<String> receiptConditions(List<BankReceiptTemplateEntity> templates) {
    return Optional.ofNullable(templates).orElse(List.of()).stream()
        .filter(Objects::nonNull)
        .filter(template -> Boolean.TRUE.equals(template.getEnabled()))
        .map(BankReceiptTemplateEntity::getGmail)
        .filter(Objects::nonNull)
        .flatMap(gmail -> buildConditions(gmail).stream())
        .distinct();
  }

  private List<String> buildConditions(Gmail gmail) {
    String from = StringUtils.isBlank(gmail.getFrom()) ? Strings.EMPTY : "from:" + gmail.getFrom().strip();
    List<String> subjects = Optional.ofNullable(gmail.getSubjects()).orElse(List.of()).stream()
        .filter(StringUtils::isNotBlank)
        .map(subject -> "subject:" + quote(subject.strip()))
        .toList();

    if (subjects.isEmpty()) {
      return from.isEmpty() ? List.of() : List.of("(" + from + ")");
    }
    String prefix = from.isEmpty() ? Strings.EMPTY : from + Strings.SPACE;
    return subjects.stream()
        .map(subject -> "(" + prefix + subject + ")")
        .toList();
  }

  private void addDate(StringJoiner query, String operator, String date) {
    if (StringUtils.isNotBlank(date)) {
      String normalizedDate = date.strip();
      DateUtil.validateGmailDateYyyyMmDd(normalizedDate);
      query.add(operator + Strings.COLON + normalizedDate);
    }
  }

  private String quote(String value) {
    return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
  }
}
