package io.github.miguelarmasabt.personal.finances.commons.movements.service;

import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementSummary;
import java.time.ZoneId;
import java.util.stream.Stream;
import io.github.miguelarmasabt.commons.properties.ApplicationProperties;
import io.github.miguelarmasabt.commons.repository.exchange.rate.api.ExchangeRateRepository;
import io.github.miguelarmasabt.commons.repository.exchange.rate.model.ExchangeRateResponseWrapper;
import io.github.miguelarmasabt.personal.finances.commons.receipts.repository.BankReceiptTemplateRepository;
import io.github.miguelarmasabt.personal.finances.commons.receipts.repository.entity.BankReceiptTemplateEntity;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyRepository;
import io.github.miguelarmasabt.commons.utils.MongoDbUtil;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.MovementSnapshot;
import io.github.miguelarmasabt.personal.finances.commons.movements.dto.params.MovementQueryParams;
import io.github.miguelarmasabt.personal.finances.commons.movements.dto.params.MovementSearchParams;
import io.github.miguelarmasabt.personal.finances.commons.movements.mapper.MovementSearchMapper;
import io.github.miguelarmasabt.personal.finances.commons.movements.mapper.DailyMovementTotalMapper;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.MovementReadStore;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.aggregation.DailyMovementTotalsAggregation;
import io.github.miguelarmasabt.commons.exceptions.UnsupportedCurrencyCodeException;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.criteria.MovementSearchCriteria;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.CursorEncoder;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementResponseDto;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementSearchResponseDto;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.DailyMovementTotalDto;
import io.smallrye.mutiny.Multi;
import io.github.miguelarmasabt.personal.finances.settings.UserPreferencesService;
import io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionDirection;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.AbstractMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@ApplicationScoped
public class MovementQueryService implements MovementQueries {

  private final MovementReadStore repository;
  private final MovementSearchMapper searchMapper;
  private final DailyMovementTotalMapper dailyExpenseTotalMapper;
  private final ApplicationProperties properties;
  private final BankReceiptTemplateRepository bankReceiptTemplateRepository;
  private final CurrencyRepository currencyRepository;
  private final UserPreferencesService preferences;

  @RestClient
  ExchangeRateRepository exchangeRateRepository;

  @Override
  public Multi<MovementResponseDto> searchMovements(String ownerId, MovementQueryParams params) {
    MovementSearchCriteria criteria = searchMapper.toSearchCriteria(ownerId, params);
    return Multi.createFrom().uni(normalizeCategoryId(criteria)
            .flatMap(search -> Uni.combine().all().unis(bankReceiptTemplateRepository.findEnabled(),
                currencyRepository.findEnabled()).asTuple()
                .map(tuple -> new SearchContext(search, tuple.getItem1(), tuple.getItem2()))))
        .onItem().transformToMulti(tuple -> {
          Map<String, String> descriptions = sourceDescriptions(tuple.templates());
          Map<String, CurrencyEntity> currencies = currencyIndex(tuple.currencies());
          return repository.search(tuple.criteria())
              .map(expense -> searchMapper.toResponseDto(expense, descriptions, currencies));
        })
        .concatenate();
  }

  @Override
  public Uni<MovementSearchResponseDto> searchMovementsByCursorPagination(String ownerId, MovementSearchParams params) {
    int pageSize = properties.business().expenses().searchCriteria().pageSize();
    MovementSearchCriteria criteria = searchMapper.toSearchCriteria(ownerId, params);
    CursorEncoder.Cursor cursor = Objects.isNull(params) || Objects.isNull(params.getEncodedCursor())
        ? null : CursorEncoder.decode(params.getEncodedCursor());
    return normalizeCategoryId(criteria)
        .flatMap(search -> repository.searchBySortPagination(search, pageSize, cursor).collect().asList())
        .flatMap(expenses -> Uni.combine().all().unis(
                bankReceiptTemplateRepository.findByCodes(expenses.stream()
                    .map(MovementSnapshot::getDetail).filter(Objects::nonNull).map(MovementSnapshot.Detail::getSource)
                    .filter(Objects::nonNull).distinct().toList()),
                currencyRepository.findEnabled())
            .asTuple()
            .map(tuple -> {
              Map<String, String> descriptions = sourceDescriptions(tuple.getItem1());
              Map<String, CurrencyEntity> currencies = currencyIndex(tuple.getItem2());
              return searchMapper.toSearchResponseDto(expenses, pageSize, descriptions, currencies);
            }));
  }

  private Uni<MovementSearchCriteria> normalizeCategoryId(MovementSearchCriteria criteria) {
    if (Objects.isNull(criteria.getCategoryId())) {
      return Uni.createFrom().item(criteria);
    }
    return MongoDbUtil.validateAndGetObjectId(criteria.getCategoryId())
        .map(id -> searchMapper.withCategoryId(criteria, id.toHexString()));
  }

  private Map<String, CurrencyEntity> currencyIndex(List<CurrencyEntity> currencies) {
    return currencies.stream().filter(currency -> Objects.nonNull(currency.getCode()))
        .collect(Collectors.toMap(CurrencyEntity::getCode, currency -> currency, (first, ignored) -> first));
  }

  @Override
  public Uni<MovementSummary> getMovementSummary(String ownerId, Instant from, Instant to, String targetCurrency) {
    return totalsContext(ownerId, targetCurrency).flatMap(context ->
        Uni.combine().all().unis(
              repository.getDailyTotals(ownerId, from, to, context.knownCurrencies(), context.zone(), TransactionDirection.EXPENSE),
              repository.getDailyTotals(ownerId, from, to, context.knownCurrencies(), context.zone(), TransactionDirection.INCOME))
            .asTuple()
            .flatMap(result -> {
              DailyMovementTotalsAggregation expenses = result.getItem1();
              DailyMovementTotalsAggregation incomes = result.getItem2();
              List<DailyMovementTotalsAggregation.DailyTotal> days =
                  Stream.concat(expenses.getDays().stream(), incomes.getDays().stream()).toList();
              return exchangeRatesFor(days, context.target().getCode())
                  .map(rates -> dailyExpenseTotalMapper.toSummary(
                      toDailyTotalDtos(expenses, context.target(), rates),
                      toDailyTotalDtos(incomes, context.target(), rates), context.target()));
            }));
  }

  private Uni<TotalsContext> totalsContext(String ownerId, String requestedTargetCurrency) {
    return Uni.combine().all().unis(preferences.find(ownerId), currencyRepository.findEnabled())
        .asTuple().map(result -> {
          UserPreferencesService.Preferences account = result.getItem1();
          List<CurrencyEntity> currencies = result.getItem2();
          Map<String, CurrencyEntity> currencyByCode = currencyIndex(currencies);
          String normalizedTarget = Optional.ofNullable(requestedTargetCurrency)
              .map(String::trim)
              .filter(code -> !code.isEmpty())
              .map(code -> code.toUpperCase(java.util.Locale.ROOT))
              .orElse(null);
          CurrencyEntity target = Objects.isNull(normalizedTarget)
              ? Optional.ofNullable(account.currency()).map(currencyByCode::get)
                  .orElseGet(() -> currencyRepository.defaultCurrencyFrom(currencies))
              : currencyByCode.get(normalizedTarget);
          if (Objects.isNull(target) || !target.isEnabled()) {
            throw new UnsupportedCurrencyCodeException(normalizedTarget);
          }
          return new TotalsContext(target, List.copyOf(currencyByCode.keySet()), account.timeZone());
        });
  }

  private record TotalsContext(CurrencyEntity target, List<String> knownCurrencies, ZoneId zone) {
  }

  private List<DailyMovementTotalDto> toDailyTotalDtos(
      DailyMovementTotalsAggregation aggregation, CurrencyEntity targetCurrency,
      Map<String, Optional<BigDecimal>> rates) {
    return aggregation.getDays().stream()
        .map(day -> {
          BigDecimal total = day.getTotalsByCurrency().stream()
              .map(currencyTotal -> {
                if (targetCurrency.getCode().equals(currencyTotal.getCurrency())) {
                  return currencyTotal.getTotal();
                }
                return rates.getOrDefault(currencyTotal.getCurrency(), Optional.empty())
                    .map(rate -> currencyTotal.getTotal().multiply(rate)
                        .setScale(targetCurrency.getDecimalPrecision(), RoundingMode.HALF_UP))
                    .orElse(BigDecimal.ZERO);
              })
              .reduce(BigDecimal.ZERO, BigDecimal::add);
          return Map.entry(day.getDate(), total);
        })
        .filter(dayTotal -> dayTotal.getValue().signum() > 0)
        .map(dayTotal -> dailyExpenseTotalMapper.toDto(dayTotal.getKey(), dayTotal.getValue(), targetCurrency))
        .toList();
  }

  private Uni<Map<String, Optional<BigDecimal>>> exchangeRatesFor(
      List<DailyMovementTotalsAggregation.DailyTotal> days, String targetCurrency) {
    Set<String> currencies = days.stream()
        .flatMap(day -> day.getTotalsByCurrency().stream())
        .map(DailyMovementTotalsAggregation.CurrencyTotal::getCurrency)
        .filter(code -> !targetCurrency.equals(code))
        .collect(Collectors.toSet());
    if (currencies.isEmpty()) {
      return Uni.createFrom().item(Map.of());
    }

    return Multi.createFrom().iterable(currencies)
        .onItem().transformToUniAndMerge(currency -> getExchangeRate(currency, targetCurrency)
            .map(rate -> new AbstractMap.SimpleImmutableEntry<>(currency, rate)))
        .collect().asList()
        .map(entries -> entries.stream().collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue)));
  }

  private Uni<Optional<BigDecimal>> getExchangeRate(String currency, String targetCurrency) {
    return exchangeRateRepository.getExchangeRate(currency, targetCurrency)
        .map(this::usableRate)
        .onItem().ifNull().continueWith(Optional.empty())
        .onFailure().recoverWithItem(Optional.empty());
  }

  private Optional<BigDecimal> usableRate(ExchangeRateResponseWrapper response) {
    return Optional.ofNullable(response)
        .map(ExchangeRateResponseWrapper::getRate)
        .filter(rate -> rate.signum() > 0);
  }

  private Map<String, String> sourceDescriptions(List<BankReceiptTemplateEntity> templates) {
    return templates.stream()
        .filter(template -> Objects.nonNull(template.getCode()))
        .collect(Collectors.toMap(BankReceiptTemplateEntity::getCode,
            template -> Objects.nonNull(template.getShortDescription()) && !template.getShortDescription().isBlank()
                ? template.getShortDescription()
                : Objects.nonNull(template.getDescription()) ? template.getDescription() : template.getCode(),
            (first, ignored) -> first));
  }

  private record SearchContext(MovementSearchCriteria criteria, List<BankReceiptTemplateEntity> templates,
                               List<CurrencyEntity> currencies) {
  }
}
