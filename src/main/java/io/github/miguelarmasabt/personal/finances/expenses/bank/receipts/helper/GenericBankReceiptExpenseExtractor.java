package io.github.miguelarmasabt.personal.finances.expenses.bank.receipts.helper;

import io.github.miguelarmasabt.commons.constants.CurrencyConstants;
import io.github.miguelarmasabt.commons.utils.DateUtil;
import io.github.miguelarmasabt.constants.Strings;
import io.github.miguelarmasabt.personal.finances.expenses.bank.receipts.exceptions.UnsupportedBankReceiptDateModeException;
import io.github.miguelarmasabt.personal.finances.expenses.bank.receipts.repository.entity.BankReceiptTemplateEntity;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyRepository;
import io.github.miguelarmasabt.personal.finances.expenses.bank.receipts.utils.ExtractExpenseUtil;
import io.github.miguelarmasabt.personal.finances.expenses.sync.dto.response.ExtractExpenseResponseDto;
import io.github.miguelarmasabt.commons.repository.google.model.MessageContentResponseWrapper;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import org.jboss.logging.Logger;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoField;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@ApplicationScoped
@RequiredArgsConstructor
public class GenericBankReceiptExpenseExtractor {

  private final CurrencyRepository currencyRepository;

  private static final int REGEX_FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
  private static final int DEFAULT_GROUP = 1;

  private static final String UNKNOWN = "UNKNOWN";
  private static final String LOCAL_DATE_TIME = "LOCAL_DATE_TIME";
  private static final String LOCAL_DATE = "LOCAL_DATE";
  private static final String SPLIT_DATE_TIME = "SPLIT_DATE_TIME";

  private static final Logger log = Logger.getLogger(GenericBankReceiptExpenseExtractor.class);

  public Uni<ExtractExpenseResponseDto> toDto(MessageContentResponseWrapper messageContent,
                                              BankReceiptTemplateEntity template) {
    String htmlBody = ExtractExpenseUtil.extractHtmlBody(messageContent.getPayload());
    String text = ExtractExpenseUtil.toPlainText(htmlBody);

    return currencyRepository.findEnabled().map(currencies -> {
      Instant date = extractDate(text, template);
      AmountAndCurrency amountAndCurrency = extractAmountAndCurrency(text, template, currencies);
      String recipient = extractRecipient(text, template);
      return ExtractExpenseResponseDto.builder()
            .gmailMessageId(messageContent.getId())
            .gmailMessageReceivedAt(toGmailInternalDate(messageContent))
            .date(date)
            .currency(amountAndCurrency.currency())
            .amount(amountAndCurrency.amount())
            .detail(
                ExtractExpenseResponseDto.ExpenseDetail.builder()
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
      log.errorf("%s | amount/currency did not match | regex=%s | text=%s",
          template.getCode(), config.getRegex(), text);
      return new AmountAndCurrency(BigDecimal.ZERO, CurrencyConstants.UNKNOWN);
    }

    String rawAmount = matcher.group(config.getAmountGroup());
    String rawCurrency = matcher.group(config.getCurrencyGroup());

    String normalizedAmount = rawAmount.contains(Strings.DOT)
        ? rawAmount.replace(Strings.COMMA, Strings.EMPTY)
        : rawAmount.replace(Strings.COMMA, Strings.DOT);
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
    ZoneId zoneId = Optional.ofNullable(config.getZoneId())
        .map(ZoneId::of)
        .orElse(DateUtil.LIMA_ZONE_ID);

    DateTimeFormatter formatter = new DateTimeFormatterBuilder()
        .parseCaseInsensitive()
        .appendPattern(config.getPattern())
        .parseDefaulting(ChronoField.ERA, 1)
        .toFormatter(Locale.forLanguageTag(Optional.ofNullable(config.getLocale()).orElse("es-PE")))
        .withResolverStyle(ResolverStyle.STRICT);

    if (LOCAL_DATE.equalsIgnoreCase(config.getMode())) {
      LocalDate localDate = LocalDate.parse(rawDate, formatter);
      return localDate.atStartOfDay(zoneId).toInstant();
    }

    if (LOCAL_DATE_TIME.equalsIgnoreCase(config.getMode())
        || SPLIT_DATE_TIME.equalsIgnoreCase(config.getMode())) {
      LocalDateTime localDateTime = LocalDateTime.parse(rawDate, formatter);
      return localDateTime.atZone(zoneId).toInstant();
    }

    throw new UnsupportedBankReceiptDateModeException(String.valueOf(config.getMode()));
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
    String normalized = rawCurrency.trim();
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
