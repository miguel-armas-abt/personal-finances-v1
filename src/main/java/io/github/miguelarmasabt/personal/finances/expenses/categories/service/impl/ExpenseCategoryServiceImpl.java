package io.github.miguelarmasabt.personal.finances.expenses.categories.service.impl;

import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyRepository;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.commons.exceptions.UnsupportedCurrencyCodeException;
import io.github.miguelarmasabt.commons.exceptions.CurrencyPrecisionExceededException;
import io.github.miguelarmasabt.personal.finances.expenses.categories.dto.request.ExpenseCategoryRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.categories.helper.ExpenseCategoryMonthlyTotalResolver;
import io.github.miguelarmasabt.personal.finances.expenses.categories.mapper.ExpenseCategoryMapper;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.ExpenseCategoryRepository;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.entity.ExpenseCategoryEntity;
import io.github.miguelarmasabt.personal.finances.expenses.categories.service.ExpenseCategoryService;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseRepository;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryResponse;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryResponseDto;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

@ApplicationScoped
@RequiredArgsConstructor
public class ExpenseCategoryServiceImpl implements ExpenseCategoryService {

  private final ExpenseCategoryRepository categoryRepository;
  private final ExpenseCategoryMapper mapper;
  private final ExpenseRepository expenseRepository;
  private final ExpenseCategoryMonthlyTotalResolver monthlyTotalResolver;
  private final CurrencyRepository currencyRepository;

  @Override
  public Uni<ExpenseCategoryResponseDto> findAllCategories(String userCode) {
    return categoryRepository.findById(userCode)
        .flatMap(entity -> resolveCategoriesWithExcess(userCode, entity));
  }

  @Override
  public Uni<List<ExpenseCategoryResponse>> findAllAssignableCategories(String userCode) {
    return findAllCategories(userCode)
        .map(categories -> Optional.ofNullable(categories)
            .map(ExpenseCategoryResponseDto::getCategories)
            .orElse(List.of())
            .stream()
            .filter(Objects::nonNull)
            .filter(category -> StringUtils.isNotBlank(category.getName()))
            .filter(category -> Objects.nonNull(category.getRecipientPatterns()))
            .filter(category -> !category.getRecipientPatterns().isEmpty())
            .toList());
  }

  @Override
  public Uni<Void> updateCategories(String userCode, ExpenseCategoryRequestDto categoryRequest) {
    Uni<CurrencyEntity> currency =
        Objects.isNull(categoryRequest.getCurrency()) || categoryRequest.getCurrency().isBlank()
            ? currencyRepository.findDefaultEnabled()
            : currencyRepository.findEnabledByCode(categoryRequest.getCurrency().trim().toUpperCase(java.util.Locale.ROOT));
    return currency.onItem().ifNull().failWith(() -> new UnsupportedCurrencyCodeException(categoryRequest.getCurrency()))
        .flatMap(selected -> {
          Optional.ofNullable(categoryRequest.getCategories()).orElse(List.of()).stream()
              .map(ExpenseCategoryRequestDto.Category::getLimit)
              .filter(Objects::nonNull)
              .map(java.math.BigDecimal::stripTrailingZeros)
              .map(java.math.BigDecimal::scale)
              .filter(scale -> scale > selected.getDecimalPrecision())
              .findAny()
              .ifPresent(ignored -> {
                throw new CurrencyPrecisionExceededException(selected.getCode(), selected.getDecimalPrecision());
              });
          categoryRequest.setCurrency(selected.getCode());
          return categoryRepository.updateByUserCode(mapper.toEntity(userCode, categoryRequest));
        });
  }

  private Uni<ExpenseCategoryResponseDto> resolveCategoriesWithExcess(String userCode,
                                                                      ExpenseCategoryEntity categoryEntity) {
    if (Objects.isNull(categoryEntity) ||
        Objects.isNull(categoryEntity.getCategories()) ||
        categoryEntity.getCategories().isEmpty()) {
      return Uni.createFrom().item(mapper.empty());
    }

    ExpenseCategoryResponseDto categoryResponse = mapper.toResponseDto(categoryEntity);
    Uni<CurrencyEntity> selectedCurrency = Optional.ofNullable(categoryEntity.getCurrency())
        .map(currency -> currencyRepository.findEnabledByCode(currency.trim().toUpperCase(java.util.Locale.ROOT)))
        .orElseGet(currencyRepository::findDefaultEnabled);
    return selectedCurrency
        .onItem().ifNull().failWith(() -> new UnsupportedCurrencyCodeException(categoryEntity.getCurrency()))
        .flatMap(currency -> {
          String calculationCurrency = currency.getCode();
          categoryResponse.setCurrency(mapper.toCurrency(currency));
          return expenseRepository.getCurrentMonthTotalsByCategory(userCode)
              .flatMap(monthlyTotals -> monthlyTotalResolver.resolveTotalsInCalculationCurrency(calculationCurrency, monthlyTotals))
              .map(homologatedTotals -> mapper.mapExcess(categoryResponse, homologatedTotals));
        });
  }

}
