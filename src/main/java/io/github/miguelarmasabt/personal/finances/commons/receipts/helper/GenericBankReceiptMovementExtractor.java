package io.github.miguelarmasabt.personal.finances.commons.receipts.helper;

import io.github.miguelarmasabt.commons.constants.CurrencyConstants;
import io.github.miguelarmasabt.constants.Strings;
import io.github.miguelarmasabt.personal.finances.commons.receipts.exceptions.UnsupportedBankReceiptDateModeException;
import io.github.miguelarmasabt.personal.finances.commons.receipts.repository.entity.BankReceiptTemplateEntity;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyRepository;
import io.github.miguelarmasabt.personal.finances.commons.receipts.utils.BankReceiptContent;
import io.github.miguelarmasabt.personal.finances.commons.movements.sync.dto.response.ExtractedMovement;
import io.github.miguelarmasabt.commons.repository.google.model.MessageContentResponseWrapper;
import io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionDirection;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import org.jboss.logging.Logger;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoField;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalQueries;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@ApplicationScoped
@RequiredArgsConstructor
public class GenericBankReceiptMovementExtractor {

  private final CurrencyRepository currencyRepository;

  private static final int REGEX_FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
  private static final int DEFAULT_GROUP = 1;

  private static final String UNKNOWN = "UNKNOWN";
  private static final String LOCAL_DATE_TIME = "LOCAL_DATE_TIME";
  private static final String LOCAL_DATE = "LOCAL_DATE";
  private static final String SPLIT_DATE_TIME = "SPLIT_DATE_TIME";

  private static final Logger log = Logger.getLogger(GenericBankReceiptMovementExtractor.class);

  public Uni<ExtractedMovement> toDto(MessageContentResponseWrapper messageContent, BankReceiptTemplateEntity template) {
    return toDto(messageContent, template, loadCurrencies());
  }

  Uni<List<CurrencyEntity>> loadCurrencies() {
    return currencyRepository.findEnabled();
  }

  Uni<ExtractedMovement> toDto(MessageContentResponseWrapper messageContent, BankReceiptTemplateEntity template,
      Uni<List<CurrencyEntity>> catalog) {
    String htmlBody = BankReceiptContent.extractHtmlBody(messageContent.getPayload());
    String text = BankReceiptContent.toPlainText(htmlBody);

    return catalog.map(currencies -> {
      Instant date = extractDate(text, template);
      AmountAndCurrency amountAndCurrency = extractAmountAndCurrency(text, template, currencies);
      String recipient = extractRecipient(text, template);
      return ExtractedMovement.builder()
            .gmailMessageId(messageContent.getId())
            .gmailMessageReceivedAt(toGmailInternalDate(messageContent))
            .date(date)
            .direction(Objects.requireNonNullElse(template.getDirection(), TransactionDirection.EXPENSE))
            .incomeType(template.getDirection() == TransactionDirection.INCOME ? template.getIncomeType() : null)
            .incomeCadence(template.getDirection() == TransactionDirection.INCOME ? template.getIncomeCadence() : null)
            .currency(amountAndCurrency.currency())
            .amount(amountAndCurrency.amount())
            .detail(
                ExtractedMovement.ReceiptDetail.builder()
                    .recipient(recipient)
                    .source(template.getCode())
                    .build()
            )
            .build();
    });
  }

  private Instant toGmailInternalDate(MessageContentResponseWrapper messageContent) {
    return Instant.ofEpochMilli(Long.parseLong(messageContent.getInternalDate()));
  }

  private String extractRecipient(String text, BankReceiptTemplateEntity template) {
    BankReceiptTemplateEntity.RegexField config = template.getExtraction().getRecipient();

    return extractGroup(text, config.getRegex(), resolveGroup(config.getGroup()))
        .map(String::trim)
        .filter(value -> !value.isBlank())
        .orElseGet(() -> Optional.ofNullable(config.getDefaultValue()).orElse(UNKNOWN));
  }

  private AmountAndCurrency extractAmountAndCurrency(String text, BankReceiptTemplateEntity template,
                                                      java.util.List<CurrencyEntity> currencies) {
    BankReceiptTemplateEntity.AmountCurrency config = template.getExtraction().getAmountCurrency();
    Matcher matcher = Pattern.compile(config.getRegex(), REGEX_FLAGS).matcher(text);

    if (!matcher.find()) {
      log.warnf("%s | receipt amount/currency did not match template", template.getCode());
      return new AmountAndCurrency(BigDecimal.ZERO, CurrencyConstants.UNKNOWN);
    }

    String rawAmount = matcher.group(config.getAmountGroup());
    String rawCurrency = matcher.group(config.getCurrencyGroup());

    String compactAmount = rawAmount.replace(Strings.SPACE, Strings.EMPTY);
    String normalizedAmount = compactAmount.lastIndexOf(',') > compactAmount.lastIndexOf('.')
        ? compactAmount.replace(Strings.DOT, Strings.EMPTY).replace(Strings.COMMA, Strings.DOT)
        : compactAmount.replace(Strings.COMMA, Strings.EMPTY);
    BigDecimal amount = new BigDecimal(normalizedAmount);
    String currency = resolveCurrency(rawCurrency, currencies);

    return new AmountAndCurrency(amount, currency);
  }

  private Instant extractDate(String text, BankReceiptTemplateEntity template) {
    BankReceiptTemplateEntity.DateField config = template.getExtraction().getDate();
    Matcher matcher = Pattern.compile(config.getRegex(), REGEX_FLAGS).matcher(text);

    if (!matcher.find()) {
      log.warnf("%s | receipt date did not match template", template.getCode());
      return null;
    }

    String rawDate = buildRawDate(config, matcher);
    String normalizedDate = applyReplacements(rawDate, config.getReplacements());

    try {
      return parseDate(normalizedDate, config);
    } catch (DateTimeException ex) {
      log.warnf("%s | receipt date could not be parsed", template.getCode());
      return null;
    }
  }

  private String buildRawDate(BankReceiptTemplateEntity.DateField config, Matcher matcher) {
    if (SPLIT_DATE_TIME.equalsIgnoreCase(config.getMode())) {
      String datePart = matcher.group(config.getDateGroup());
      String timePart = matcher.group(config.getTimeGroup());
      String separator = Optional.ofNullable(config.getDateTimeSeparator()).orElse(Strings.SPACE);
      return datePart + separator + timePart;
    }

    return matcher.group(resolveGroup(config.getGroup()));
  }

  private Instant parseDate(String rawDate, BankReceiptTemplateEntity.DateField config) {
    DateTimeFormatter formatter = new DateTimeFormatterBuilder()
        .parseCaseInsensitive()
        .appendPattern(config.getPattern())
        .parseDefaulting(ChronoField.ERA, 1)
        .toFormatter(Locale.forLanguageTag(Optional.ofNullable(config.getLocale()).orElse("es-PE")))
        .withResolverStyle(ResolverStyle.STRICT);

    if (LOCAL_DATE.equalsIgnoreCase(config.getMode())) {
      LocalDate localDate = LocalDate.parse(rawDate, formatter);
      return localDate.atStartOfDay(receiptZone(config)).toInstant();
    }

    if (LOCAL_DATE_TIME.equalsIgnoreCase(config.getMode())
        || SPLIT_DATE_TIME.equalsIgnoreCase(config.getMode())) {
      TemporalAccessor parsed = formatter.parse(rawDate);
      if (parsed.isSupported(ChronoField.OFFSET_SECONDS)) {
        return OffsetDateTime.from(parsed).toInstant();
      }
      LocalDateTime localDateTime = LocalDateTime.from(parsed);
      ZoneId zoneId = Optional.ofNullable(parsed.query(TemporalQueries.zoneId()))
          .orElseGet(() -> receiptZone(config));
      List<ZoneOffset> offsets = zoneId.getRules().getValidOffsets(localDateTime);
      if (offsets.isEmpty()) {
        throw new DateTimeException("Receipt local time is missing in its source time zone");
      }
      return localDateTime.toInstant(offsets.getFirst());
    }

    throw new UnsupportedBankReceiptDateModeException(String.valueOf(config.getMode()));
  }

  private ZoneId receiptZone(BankReceiptTemplateEntity.DateField config) {
    return Optional.ofNullable(config.getZoneId())
        .map(ZoneId::of)
        .orElseThrow(() -> new DateTimeException("Receipt template source time zone is required"));
  }

  private Optional<String> extractGroup(String text, String regex, int group) {
    Matcher matcher = Pattern.compile(regex, REGEX_FLAGS).matcher(text);
    return matcher.find()
        ? Optional.ofNullable(matcher.group(group))
        : Optional.empty();
  }

  private int resolveGroup(Integer group) {
    return Optional.ofNullable(group).orElse(DEFAULT_GROUP);
  }

  private String applyReplacements(String value, Map<String, String> replacements) {
    String result = value;

    for (Map.Entry<String, String> entry : Optional.ofNullable(replacements).orElse(Map.of()).entrySet()) {
      result = Pattern.compile(Pattern.quote(entry.getKey()), REGEX_FLAGS)
          .matcher(result)
          .replaceAll(entry.getValue());
    }

    return result;
  }

  private String resolveCurrency(String rawCurrency, java.util.List<CurrencyEntity> currencies) {
    if (Objects.isNull(rawCurrency) || rawCurrency.isBlank()) {
      return CurrencyConstants.UNKNOWN;
    }
    String normalized = rawCurrency.replace(Strings.SPACE, Strings.EMPTY).trim();
    return currencies.stream()
        .filter(CurrencyEntity::isEnabled)
        .filter(currency -> currency.getCode().equalsIgnoreCase(normalized)
            || currency.getSymbol().equalsIgnoreCase(normalized)
            || Optional.ofNullable(currency.getAliases()).orElse(java.util.List.of()).stream()
                .anyMatch(alias -> alias.equalsIgnoreCase(normalized)))
        .map(CurrencyEntity::getCode)
        .findFirst()
        .orElse(CurrencyConstants.UNKNOWN);
  }

  private record AmountAndCurrency(BigDecimal amount, String currency) {
  }
}
