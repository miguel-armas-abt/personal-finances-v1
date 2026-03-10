package io.github.miguelarmasabt.personal.finances.expenses.categories.mapper;

import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseBudgetSummary;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseBudgetTotal;
import java.math.RoundingMode;
import java.util.List;
import java.util.TreeMap;
import java.util.Comparator;
import java.util.Map;
import io.github.miguelarmasabt.config.MappingConfig;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.personal.finances.expenses.categories.dto.request.ExpenseCategoryRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.entity.ExpenseCategoryEntity;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryCurrency;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import io.github.miguelarmasabt.personal.finances.expenses.categories.model.CategoryBudgetPeriod;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.CategoryIcon;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.CategoryBudgetWindow;
import io.github.miguelarmasabt.personal.finances.expenses.categories.utils.CategoryName;
import java.util.Optional;

import java.math.BigDecimal;
import java.util.Objects;

@Mapper(config = MappingConfig.class)
public interface ExpenseCategoryMapper {

  @Mapping(target = "id", expression = "java(category.getId().toHexString())")
  @Mapping(target = "name", source = "category.name")
  @Mapping(target = "icon", source = "category.iconStyle")
  @Mapping(target = "currency", source = "currency")
  @Mapping(target = "limit.amount", source = "category.limit")
  @Mapping(target = "budgetPeriod", source = "category.budgetPeriod", defaultValue = "MONTHLY")
  @Mapping(target = "budgetStart", ignore = true)
  @Mapping(target = "budgetEndExclusive", ignore = true)
  ExpenseCategoryResponse toCategory(ExpenseCategoryEntity category, CurrencyEntity currency);

  ExpenseCategoryCurrency toCurrency(CurrencyEntity currency);

  @Mapping(target = "id", ignore = true)
  @Mapping(target = "ownerId", ignore = true)
  @Mapping(target = "iconStyle", ignore = true)
  ExpenseCategoryEntity toEntity(ExpenseCategoryRequestDto request);

  default ExpenseCategoryEntity newCategory(String ownerId, ExpenseCategoryRequestDto request,
      CurrencyEntity currency) {
    ExpenseCategoryEntity category = toEntity(request);
    category.setOwnerId(ownerId);
    category.setName(CategoryName.normalize(category.getName()));
    category.setIconStyle(configuredIcon(request.getIcon()).orElse(null));
    category.setCurrency(currency.getCode());
    category.setBudgetPeriod(Objects.requireNonNullElse(category.getBudgetPeriod(), CategoryBudgetPeriod.MONTHLY));
    return category;
  }

  default ExpenseCategoryEntity updatedCategory(ExpenseCategoryEntity existing, ExpenseCategoryRequestDto request,
      CurrencyEntity currency) {
    ExpenseCategoryEntity category = toEntity(request);
    category.setId(existing.getId());
    category.setOwnerId(existing.getOwnerId());
    category.setName(CategoryName.normalize(category.getName()));
    category.setIconStyle(Objects.isNull(request.getIcon()) ? existing.getIconStyle()
        : configuredIcon(request.getIcon()).orElse(null));
    category.setCurrency(currency.getCode());
    category.setBudgetPeriod(Objects.requireNonNullElseGet(category.getBudgetPeriod(),
        () -> Objects.requireNonNullElse(existing.getBudgetPeriod(), CategoryBudgetPeriod.MONTHLY)));
    category.setMatching(Objects.isNull(category.getMatching()) ? existing.getMatching() : category.getMatching());
    category.setRecipientPatterns(Objects.isNull(category.getRecipientPatterns())
        ? existing.getRecipientPatterns() : category.getRecipientPatterns());
    return category;
  }

  private static Optional<CategoryIcon> configuredIcon(CategoryIcon icon) {
    return Optional.ofNullable(icon)
        .filter(value -> Objects.nonNull(value.getName()) || Objects.nonNull(value.getColor()));
  }

  default ExpenseCategoryResponse withWindowBalance(ExpenseCategoryResponse category, CategoryBudgetWindow window,
      BigDecimal spent) {
    category.setBudgetStart(window.start().toString());
    category.setBudgetEndExclusive(window.endExclusive().toString());
    return withBalance(category, spent);
  }

  default ExpenseCategoryResponse withBalance(ExpenseCategoryResponse category, BigDecimal spent) {
    BigDecimal limit = new BigDecimal(category.getLimit().getAmount());
    category.getLimit().setBalance(limit.subtract(spent).toPlainString());
    category.getLimit().setIsExceeded(spent.compareTo(limit) > 0);
    BigDecimal usage = limit.signum() > 0
        ? spent.divide(limit, 12, RoundingMode.HALF_UP).max(BigDecimal.ZERO).min(BigDecimal.ONE)
        : spent.signum() > 0 ? BigDecimal.ONE : BigDecimal.ZERO;
    category.getLimit().setUsageRatio(usage.doubleValue());
    return category;
  }

  default ExpenseBudgetSummary toBudgetSummary(List<ExpenseCategoryResponse> categories) {
    Map<BudgetKey, BigDecimal> amounts = new TreeMap<>(
        Comparator.comparing(BudgetKey::period).thenComparing(key -> key.currency().getCode()));
    for (ExpenseCategoryResponse category : categories) {
      BudgetKey key = new BudgetKey(category.getBudgetPeriod(), category.getCurrency());
      amounts.merge(key, new BigDecimal(category.getLimit().getAmount()), BigDecimal::add);
    }
    List<ExpenseBudgetTotal> totals = amounts.entrySet().stream().map(entry -> {
      ExpenseBudgetTotal total = new ExpenseBudgetTotal();
      total.setBudgetPeriod(entry.getKey().period());
      total.setCurrency(entry.getKey().currency());
      total.setAmount(entry.getValue().toPlainString());
      return total;
    }).toList();
    ExpenseBudgetSummary result = new ExpenseBudgetSummary();
    result.setCategories(categories);
    result.setTotals(totals);
    return result;
  }

  record BudgetKey(io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryBudgetPeriod period, ExpenseCategoryCurrency currency) {
  }
}
