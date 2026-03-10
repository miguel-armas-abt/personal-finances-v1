package io.github.miguelarmasabt.personal.finances.commons.receipts;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.miguelarmasabt.commons.repository.google.model.MessageContentResponseWrapper;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyRepository;
import io.github.miguelarmasabt.personal.finances.commons.receipts.helper.GenericBankReceiptMovementExtractor;
import io.github.miguelarmasabt.personal.finances.commons.receipts.repository.entity.BankReceiptTemplateEntity;
import io.github.miguelarmasabt.personal.finances.incomes.model.IncomeCadence;
import io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionDirection;
import io.smallrye.mutiny.Uni;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReceiptSourceTimeZoneTest {

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "America/New_York | 2026-07-01 12:00 | uuuu-MM-dd HH:mm | 2026-07-01T16:00:00Z",
      "America/New_York | 2026-01-01 12:00 | uuuu-MM-dd HH:mm | 2026-01-01T17:00:00Z",
      "America/New_York | 2026-11-01 01:30-05:00 | uuuu-MM-dd HH:mmXXX | 2026-11-01T06:30:00Z",
      "America/New_York | 2026-11-01 01:30 | uuuu-MM-dd HH:mm | 2026-11-01T05:30:00Z",
      "America/New_York | 2026-03-08 02:30 | uuuu-MM-dd HH:mm |",
      " | 2026-07-01 12:00 | uuuu-MM-dd HH:mm |",
      " | 2026-07-01 12:00-05:00 | uuuu-MM-dd HH:mmXXX | 2026-07-01T17:00:00Z"
  })
  @DisplayName("Given a receipt source zone and optional explicit offset, when extracting, then store the correct UTC instant")
  void givenSourceZone_WhenExtractingReceipt_ThenResolveUtc(String zone, String localDate, String pattern, String utc)
      throws Exception {
    CurrencyRepository currencies = mock(CurrencyRepository.class);
    CurrencyEntity usd = new CurrencyEntity();
    usd.setCode("USD");
    usd.setEnabled(true);
    when(currencies.findEnabled()).thenReturn(Uni.createFrom().item(List.of(usd)));

    BankReceiptTemplateEntity template = new BankReceiptTemplateEntity();
    template.setCode("TEST_SOURCE");
    template.setExtraction(new BankReceiptTemplateEntity.Extraction(
        new BankReceiptTemplateEntity.RegexField("Comercio (.+?) Monto", 1, "UNKNOWN"),
        new BankReceiptTemplateEntity.AmountCurrency("Monto ([0-9]+) (USD)", 1, 2),
        new BankReceiptTemplateEntity.DateField("Fecha (.+)$", 1, "LOCAL_DATE_TIME", pattern, "en", zone,
            null, null, null, null, null)));
    template.setDirection(TransactionDirection.INCOME);
    template.setIncomeType("SALARY");
    template.setIncomeCadence(IncomeCadence.MONTHLY);
    String html = "<p>Comercio Prueba Monto 10 USD Fecha " + localDate + "</p>";
    String content = Base64.getUrlEncoder().encodeToString(html.getBytes(StandardCharsets.UTF_8));
    MessageContentResponseWrapper receipt = new ObjectMapper().readValue("""
        {"id":"test","internalDate":"1767225600000","payload":{"mimeType":"text/html","body":{"data":"%s"}}}
        """.formatted(content), MessageContentResponseWrapper.class);

    var extracted = new GenericBankReceiptMovementExtractor(currencies).toDto(receipt, template).await().indefinitely();

    assertThat(Optional.ofNullable(extracted.getDate())).isEqualTo(Optional.ofNullable(utc).map(Instant::parse));
    assertThat(extracted.getDirection()).isEqualTo(TransactionDirection.INCOME);
    assertThat(extracted.getIncomeType()).isEqualTo("SALARY");
    assertThat(extracted.getIncomeCadence()).isEqualTo(IncomeCadence.MONTHLY);
    assertThat(extracted.getCurrency()).isEqualTo("USD");
    assertThat(extracted.getAmount()).isEqualByComparingTo("10");
    assertThat(extracted.getGmailMessageReceivedAt()).isEqualTo(Instant.parse("2026-01-01T00:00:00Z"));
  }
}
