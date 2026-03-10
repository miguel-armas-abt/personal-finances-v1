package io.github.miguelarmasabt.personal.finances.expenses.crud.service;

import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyRepository;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.ExpenseCategoryRepository;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.entity.ExpenseCategoryEntity;
import io.github.miguelarmasabt.personal.finances.expenses.crud.mapper.ExpenseAnalysisMapper;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseRepository;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseRepository.AnalysisTotal;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseAnalysis;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

@ApplicationScoped
@RequiredArgsConstructor
public class ExpenseAnalysisService {

  private final ExpenseRepository expenses;
  private final ExpenseCategoryRepository categories;
  private final CurrencyRepository currencies;
  private final ExpenseAnalysisMapper mapper;

  public Uni<ExpenseAnalysis> getAnalysis(String ownerId, Instant from, Instant to) {
    return currencies.findEnabled().flatMap(enabled -> {
      Set<String> currencyCodes = enabled.stream().map(CurrencyEntity::getCode).collect(Collectors.toSet());
      return Uni.combine().all().unis(expenses.getAnalysisTotals(ownerId, from, to, currencyCodes),
              categories.findAllForOwner(ownerId))
          .asTuple().map(result -> mapper.toResponse(summarize(result.getItem1(), result.getItem2())));
    });
  }

  private List<CurrencySummary> summarize(List<AnalysisTotal> totals, List<ExpenseCategoryEntity> catalog) {
    Map<String, String> names = catalog.stream()
        .collect(Collectors.toMap(category -> category.getId().toHexString(), ExpenseCategoryEntity::getName));
    Map<String, List<AnalysisTotal>> byCurrency = totals.stream()
        .collect(Collectors.groupingBy(AnalysisTotal::currency, TreeMap::new, Collectors.toList()));
    return byCurrency.entrySet().stream().map(entry -> {
      BigDecimal total = entry.getValue().stream().map(AnalysisTotal::amount)
          .reduce(BigDecimal.ZERO, BigDecimal::add);
      List<CategorySummary> breakdown = entry.getValue().stream()
          .map(category -> summarizeCategory(category, names, total))
          .sorted(Comparator.comparing(CategorySummary::amount).reversed()
              .thenComparing(category -> StringUtils.defaultString(category.name()))
              .thenComparing(category -> StringUtils.defaultString(category.categoryId())))
          .toList();
      return new CurrencySummary(entry.getKey(), total, breakdown);
    }).toList();
  }

  private CategorySummary summarizeCategory(AnalysisTotal category, Map<String, String> names, BigDecimal total) {
    BigDecimal amount = category.amount();
    String name = names.getOrDefault(category.categoryId(), category.categoryName());
    double ratio = amount.divide(total, 12, RoundingMode.HALF_UP).doubleValue();
    int percentage = amount.movePointRight(2).divide(total, 0, RoundingMode.HALF_UP).intValueExact();
    return new CategorySummary(StringUtils.trimToNull(category.categoryId()), StringUtils.trimToNull(name),
        amount, ratio, percentage);
  }

  public record CurrencySummary(String currency, BigDecimal totalAmount, List<CategorySummary> categories) {
  }

  public record CategorySummary(String categoryId, String name, BigDecimal amount, double ratio, int percentage) {
  }
}
