package io.github.miguelarmasabt.personal.finances.commons.receipts.helper;

import io.github.miguelarmasabt.commons.exceptions.InvalidDateException;
import io.github.miguelarmasabt.personal.finances.commons.receipts.repository.entity.BankReceiptTemplateEntity;
import io.github.miguelarmasabt.personal.finances.commons.receipts.repository.entity.BankReceiptTemplateEntity.Gmail;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GmailQueryBuilderTest {

  private final GmailQueryBuilder builder = new GmailQueryBuilder();

  @Test
  @DisplayName("Given receipt templates and optional filters, when building the query, then apply the filters to all templates")
  void givenTemplatesAndFilters_WhenBuildingQuery_ThenApplyFiltersToAllTemplates() {
    BankReceiptTemplateEntity first = template(true, "first@example.com", List.of("Compra", "Retiro"));
    BankReceiptTemplateEntity second = template(true, "second@example.com", List.of("Notificación"));
    BankReceiptTemplateEntity disabled = template(false, "disabled@example.com", List.of("Otro"));

    String query = builder.buildBankReceiptQuery(List.of(first, second, disabled),
        "2026/01/01", "2099/03/01", "monto total");

    assertThat(query).isEqualTo("((from:first@example.com subject:\"Compra\")"
        + " OR (from:first@example.com subject:\"Retiro\")"
        + " OR (from:second@example.com subject:\"Notificación\"))"
        + " after:2026/01/01 before:2099/03/01 \"monto total\"");
  }

  @Test
  @DisplayName("Given a checkpoint and a receipt template, when optional filters are absent, then search after the checkpoint")
  void givenCheckpointAndTemplate_WhenOptionalFiltersAreAbsent_ThenSearchAfterCheckpoint() {
    BankReceiptTemplateEntity template = template(true, "first@example.com", List.of("Compra"));

    String query = builder.buildBankReceiptQuery(List.of(template), "2026/01/01", null, null);

    assertThat(query).isEqualTo("((from:first@example.com subject:\"Compra\")) after:2026/01/01");
  }

  @Test
  void givenReceiptAlternatives_whenSyncing_thenApplyTheSameEpochBoundToTheGroup() {
    BankReceiptTemplateEntity template = template(true, "bank@example.com", List.of("Compra", "Abono"));
    java.time.Instant checkpoint = java.time.Instant.ofEpochSecond(1_800_000_000L);

    assertThat(builder.buildBankReceiptQuerySince(List.of(template), checkpoint))
        .isEqualTo("{(from:bank@example.com subject:\"Compra\") (from:bank@example.com subject:\"Abono\")} after:1799999999");
    assertThat(builder.buildBankReceiptQuerySince(List.of(), checkpoint)).isEmpty();
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = " ")
  @DisplayName("Given blank or null optional filters, when building the query, then omit them")
  void givenBlankOrNullFilters_WhenBuildingQuery_ThenOmitThem(String missing) {
    assertThat(builder.buildBankReceiptQuery(null, missing, missing, missing)).isEmpty();
  }

  @Test
  @DisplayName("Given partial templates, when building the query, then include only their available conditions")
  void givenPartialTemplates_WhenBuildingQuery_ThenIncludeAvailableConditions() {
    BankReceiptTemplateEntity senderOnly = template(true, "first@example.com", null);
    BankReceiptTemplateEntity subjectOnly = template(true, null, Arrays.asList(null, " ", "Aviso"));
    BankReceiptTemplateEntity noConditions = template(true, null, null);
    BankReceiptTemplateEntity notEnabled = template(null, "other@example.com", List.of("Otro"));

    String query = builder.buildBankReceiptQuery(
        Arrays.asList(null, senderOnly, subjectOnly, noConditions, notEnabled), null, "2026/03/01", null);

    assertThat(query).isEqualTo("((from:first@example.com) OR (subject:\"Aviso\")) before:2026/03/01");
  }

  @Test
  @DisplayName("Given text with quotes, when building the query, then enclose it in one quoted phrase")
  void givenTextWithQuotes_WhenBuildingQuery_ThenEncloseItInOnePhrase() {
    assertThat(builder.buildBankReceiptQuery(null, null, null, "monto \"total\""))
        .isEqualTo("\"monto \\\"total\\\"\"");
  }

  @ParameterizedTest
  @ValueSource(strings = {"2026-02-28", "2026/02/30"})
  @DisplayName("Given an invalid date, when building the query, then reject either bound")
  void givenInvalidDate_WhenBuildingQuery_ThenRejectEitherBound(String invalidDate) {
    assertThatThrownBy(() -> builder.buildBankReceiptQuery(null, invalidDate, null, null))
        .isInstanceOf(InvalidDateException.class);
    assertThatThrownBy(() -> builder.buildBankReceiptQuery(null, null, invalidDate, null))
        .isInstanceOf(InvalidDateException.class);
  }

  private BankReceiptTemplateEntity template(Boolean enabled, String from, List<String> subjects) {
    BankReceiptTemplateEntity template = new BankReceiptTemplateEntity();
    template.setEnabled(enabled);
    template.setGmail(new Gmail(from, subjects));
    return template;
  }
}
