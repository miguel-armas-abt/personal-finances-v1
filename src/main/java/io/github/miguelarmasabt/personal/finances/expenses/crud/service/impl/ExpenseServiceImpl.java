package io.github.miguelarmasabt.personal.finances.expenses.crud.service.impl;

import io.github.miguelarmasabt.commons.properties.ApplicationProperties;
import io.github.miguelarmasabt.commons.repository.exchange.rate.api.ExchangeRateRepository;
import io.github.miguelarmasabt.commons.repository.exchange.rate.model.ExchangeRateResponseWrapper;
import io.github.miguelarmasabt.personal.finances.expenses.bank.receipts.repository.BankReceiptTemplateRepository;
import io.github.miguelarmasabt.personal.finances.expenses.bank.receipts.repository.entity.BankReceiptTemplateEntity;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyRepository;
import io.github.miguelarmasabt.commons.utils.MongoDbUtil;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.ExpenseCategoryLink;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.ExpenseCategoryRepository;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.entity.ExpenseEntity;
import io.github.miguelarmasabt.personal.finances.expenses.crud.dto.params.ExpenseQueryParams;
import io.github.miguelarmasabt.personal.finances.expenses.crud.dto.params.ExpenseSearchParams;
import io.github.miguelarmasabt.personal.finances.expenses.crud.dto.request.ExpenseSaveRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.crud.dto.request.ExpenseUpdateRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.crud.mapper.ExpenseSaveMapper;
import io.github.miguelarmasabt.personal.finances.expenses.crud.mapper.ExpenseSearchMapper;
import io.github.miguelarmasabt.personal.finances.expenses.crud.mapper.ExpenseUpdateMapper;
import io.github.miguelarmasabt.personal.finances.expenses.crud.mapper.DailyExpenseTotalMapper;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseRepository;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.aggregation.DailyExpenseTotalsAggregation;
import io.github.miguelarmasabt.commons.exceptions.UnsupportedCurrencyCodeException;
import io.github.miguelarmasabt.commons.exceptions.CurrencyPrecisionExceededException;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.criteria.ExpenseSearchCriteria;
import io.github.miguelarmasabt.personal.finances.expenses.crud.service.ExpenseService;
import io.github.miguelarmasabt.personal.finances.expenses.crud.utils.CursorEncoder;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseResponseDto;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseSaveResponseDto;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseSearchResponseDto;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.DailyExpenseTotalDto;
import io.smallrye.mutiny.Multi;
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
public class ExpenseServiceImpl implements ExpenseService {

  private final ExpenseRepository expenseRepository;
  private final ExpenseSaveMapper saveMapper;
  private final ExpenseSearchMapper searchMapper;
  private final ExpenseUpdateMapper updateMapper;
  private final DailyExpenseTotalMapper dailyExpenseTotalMapper;
  private final ApplicationProperties properties;
  private final BankReceiptTemplateRepository bankReceiptTemplateRepository;
  private final CurrencyRepository currencyRepository;
  private final ExpenseCategoryRepository categoryRepository;

  @RestClient
  ExchangeRateRepository exchangeRateRepository;

  @Override
  public Uni<ExpenseSaveResponseDto> saveExpense(String ownerId, ExpenseSaveRequestDto saveRequest) {
    return validateCurrency(saveRequest.getCurrency(), saveRequest.getAmount())
        .flatMap(currency -> {
          saveRequest.setCurrency(currency.getCode());
          ExpenseEntity expense = saveMapper.toEntity(ownerId, saveRequest);
          return categoryRepository.findCatalog(ownerId)
              .invoke(catalog -> ExpenseCategoryLink.attachById(expense.getDetail(), catalog))
              .chain(() -> expenseRepository.save(expense)).map(saveMapper::toResponse);
        });
  }

  @Override
  public Uni<Void> updateExpense(String ownerId, String expenseId, ExpenseUpdateRequestDto updateRequest) {
    if (Objects.isNull(updateRequest.getCurrency())) {
      return updateExpenseWithCategory(ownerId, expenseId, updateRequest);
    }
    return validateCurrency(updateRequest.getCurrency(), updateRequest.getAmount())
        .flatMap(currency -> {
          updateRequest.setCurrency(currency.getCode());
          return updateExpenseWithCategory(ownerId, expenseId, updateRequest);
        });
  }

  private Uni<Void> updateExpenseWithCategory(String ownerId, String expenseId, ExpenseUpdateRequestDto request) {
    ExpenseEntity update = updateMapper.toUpdateEntity(ownerId, request);
    return Uni.combine().all().unis(expenseRepository.findByIdForUser(ownerId, expenseId),
            categoryRepository.findCatalog(ownerId)).asTuple()
        .invoke(tuple -> ExpenseCategoryLink.prepareUpdate(update.getDetail(), tuple.getItem1().getDetail(), tuple.getItem2()))
        .chain(() -> expenseRepository.updateById(expenseId, update));
  }

  private Uni<CurrencyEntity> validateCurrency(String code, BigDecimal amount) {
    if (Objects.isNull(code) || code.isBlank()) {
      return Uni.createFrom().failure(new UnsupportedCurrencyCodeException(code));
    }
    String normalized = code.trim().toUpperCase(java.util.Locale.ROOT);
    return currencyRepository.findEnabledByCode(normalized)
        .onItem().ifNull().failWith(() -> new UnsupportedCurrencyCodeException(normalized))
        .invoke(currency -> {
          int scale = Optional.ofNullable(amount).map(BigDecimal::stripTrailingZeros).map(BigDecimal::scale).orElse(0);
          if (scale > currency.getDecimalPrecision()) {
            throw new CurrencyPrecisionExceededException(normalized, currency.getDecimalPrecision());
          }
        });
  }

  @Override
  public Uni<Void> deleteExpense(String ownerId, String expenseId) {
    return expenseRepository.deleteByIdForUser(ownerId, expenseId);
  }

  @Override
  public Multi<ExpenseResponseDto> searchExpenses(String ownerId, ExpenseQueryParams params) {
    ExpenseSearchCriteria criteria = searchMapper.toSearchCriteria(ownerId, params);
    return Multi.createFrom().uni(normalizeCategoryId(criteria)
            .flatMap(search -> Uni.combine().all().unis(bankReceiptTemplateRepository.findEnabled(),
                currencyRepository.findEnabled()).asTuple()))
        .onItem().transformToMulti(tuple -> {
          Map<String, String> descriptions = sourceDescriptions(tuple.getItem1());
          Map<String, CurrencyEntity> currencies = currencyIndex(tuple.getItem2());
          return expenseRepository.search(criteria)
              .map(expense -> searchMapper.toResponseDto(expense, descriptions, currencies));
        })
        .concatenate();
  }

  @Override
  public Uni<ExpenseSearchResponseDto> searchExpensesByCursorPagination(String ownerId, ExpenseSearchParams params) {
    int pageSize = properties.business().expenses().searchCriteria().pageSize();
    ExpenseSearchCriteria criteria = searchMapper.toSearchCriteria(ownerId, params);
    CursorEncoder.Cursor cursor = Objects.isNull(params) || Objects.isNull(params.getEncodedCursor())
        ? null : CursorEncoder.decode(params.getEncodedCursor());
    return normalizeCategoryId(criteria)
        .flatMap(search -> expenseRepository.searchBySortPagination(search, pageSize, cursor).collect().asList())
        .flatMap(expenses -> Uni.combine().all().unis(
                bankReceiptTemplateRepository.findByCodes(expenses.stream()
                    .map(ExpenseEntity::getDetail).filter(Objects::nonNull).map(ExpenseEntity.ExpenseDetail::getSource)
                    .filter(Objects::nonNull).distinct().toList()),
                currencyRepository.findEnabled())
            .asTuple()
            .map(tuple -> {
              Map<String, String> descriptions = sourceDescriptions(tuple.getItem1());
              Map<String, CurrencyEntity> currencies = currencyIndex(tuple.getItem2());
              return searchMapper.toSearchResponseDto(expenses, pageSize, descriptions, currencies);
            }));
  }

  private Uni<ExpenseSearchCriteria> normalizeCategoryId(ExpenseSearchCriteria criteria) {
    if (Objects.isNull(criteria.getCategoryId())) {
      return Uni.createFrom().item(criteria);
    }
    return MongoDbUtil.validateAndGetObjectId(criteria.getCategoryId())
        .invoke(id -> criteria.setCategoryId(id.toHexString())).replaceWith(criteria);
  }

  private Map<String, CurrencyEntity> currencyIndex(List<CurrencyEntity> currencies) {
    return currencies.stream().filter(currency -> Objects.nonNull(currency.getCode()))
        .collect(Collectors.toMap(CurrencyEntity::getCode, currency -> currency, (first, ignored) -> first));
  }

  @Override
  public Uni<List<DailyExpenseTotalDto>> getDailyTotals(String ownerId, Instant from, Instant to,
                                                        String requestedTargetCurrency) {
    return currencyRepository.findEnabled()
        .flatMap(currencies -> {
          Map<String, CurrencyEntity> currencyByCode = currencies.stream()
              .filter(currency -> Objects.nonNull(currency.getCode()))
              .collect(Collectors.toMap(CurrencyEntity::getCode, currency -> currency, (first, ignored) -> first));
          String normalizedTarget = Optional.ofNullable(requestedTargetCurrency)
              .map(String::trim)
              .filter(code -> !code.isEmpty())
              .map(code -> code.toUpperCase(java.util.Locale.ROOT))
              .orElse(null);
          CurrencyEntity target = Objects.isNull(normalizedTarget)
              ? currencyRepository.defaultCurrencyFrom(currencies)
              : currencyByCode.get(normalizedTarget);
          if (Objects.isNull(target) || !target.isEnabled()) {
            return Uni.createFrom().failure(new UnsupportedCurrencyCodeException(normalizedTarget));
          }
          List<String> knownCurrencies = List.copyOf(currencyByCode.keySet());
          return expenseRepository.getDailyTotals(ownerId, from, to, knownCurrencies)
              .flatMap(aggregation -> exchangeRatesFor(aggregation.getDays(), target.getCode())
                  .map(rates -> toDailyTotalDtos(aggregation, target, rates)));
        });
  }

  private List<DailyExpenseTotalDto> toDailyTotalDtos(
      DailyExpenseTotalsAggregation aggregation, CurrencyEntity targetCurrency,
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
      List<DailyExpenseTotalsAggregation.DailyTotal> days, String targetCurrency) {
    Set<String> currencies = days.stream()
        .flatMap(day -> day.getTotalsByCurrency().stream())
        .map(DailyExpenseTotalsAggregation.CurrencyTotal::getCurrency)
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
}
