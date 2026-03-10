package io.github.miguelarmasabt.personal.finances.expenses.categories.helper;

import io.github.miguelarmasabt.commons.repository.exchange.rate.api.ExchangeRateRepository;
import io.github.miguelarmasabt.commons.repository.exchange.rate.model.ExchangeRateResponseWrapper;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.aggregation.MonthlyCategoryTotalAggregation;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryCurrency;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@ApplicationScoped
public class ExpenseCategoryMonthlyTotalResolver {

  private final ExchangeRateRepository exchangeRateRepository;

  public ExpenseCategoryMonthlyTotalResolver(@RestClient ExchangeRateRepository exchangeRateRepository) {
    this.exchangeRateRepository = exchangeRateRepository;
  }

  public Uni<Map<String, BigDecimal>> resolveTotalsInCategoryCurrencies(
      Map<String, ExpenseCategoryCurrency> currencies, MonthlyCategoryTotalAggregation monthlyTotals) {
    if (Objects.isNull(monthlyTotals) ||
        Objects.isNull(monthlyTotals.getCategories()) ||
        monthlyTotals.getCategories().isEmpty()) {

      return Uni.createFrom().item(Map.of());
    }

    return Multi.createFrom().iterable(monthlyTotals.getCategories())
        .select().where(category -> Objects.nonNull(category.getCategoryId()) && currencies.containsKey(category.getCategoryId()))
        .onItem().transformToUniAndMerge(category -> {
          String id = category.getCategoryId();
          return resolveCategoryTotal(category, currencies.get(id)).map(total -> Map.entry(id, total));
        })
        .collect().asList()
        .map(entries -> {
          Map<String, BigDecimal> result = new HashMap<>();
          entries.forEach(entry -> result.merge(entry.getKey(), entry.getValue(), BigDecimal::add));
          return result;
        });
  }

  private Uni<BigDecimal> resolveCategoryTotal(MonthlyCategoryTotalAggregation.ExpenseCategory categoryTotal,
                                               ExpenseCategoryCurrency currency) {
    List<MonthlyCategoryTotalAggregation.CurrencyTotal> totalsByCurrency = categoryTotal.getTotalsByCurrency();

    return Multi.createFrom().iterable(totalsByCurrency)
        .onItem().transformToUniAndMerge(currencyTotal ->
            convert(currencyTotal.getCurrency(), currency, currencyTotal.getTotal())
        )
        .collect().asList()
        .map(values -> values.stream().reduce(BigDecimal.ZERO, BigDecimal::add));
  }

  private Uni<BigDecimal> convert(String sourceCurrency, ExpenseCategoryCurrency currency, BigDecimal amount) {
    if (Objects.isNull(amount)) {
      return Uni.createFrom().item(BigDecimal.ZERO);
    }

    if (Objects.equals(sourceCurrency, currency.getCode())) {
      return Uni.createFrom().item(amount);
    }

    return exchangeRateRepository.getExchangeRate(sourceCurrency, currency.getCode())
        .map(ExchangeRateResponseWrapper::getRate)
        .map(rate -> amount.multiply(rate).setScale(currency.getDecimalPrecision(), RoundingMode.HALF_UP));
  }
}