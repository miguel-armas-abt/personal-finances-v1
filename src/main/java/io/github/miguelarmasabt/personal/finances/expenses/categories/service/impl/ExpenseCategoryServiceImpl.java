package io.github.miguelarmasabt.personal.finances.expenses.categories.service.impl;

import com.mongodb.MongoException;
import io.github.miguelarmasabt.commons.exceptions.CurrencyPrecisionExceededException;
import io.github.miguelarmasabt.commons.exceptions.UnsupportedCurrencyCodeException;
import io.github.miguelarmasabt.commons.utils.MongoDbUtil;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyRepository;
import io.github.miguelarmasabt.personal.finances.expenses.categories.dto.request.ExpenseCategoryRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.categories.exceptions.InvalidCategoryIdentityException;
import io.github.miguelarmasabt.personal.finances.expenses.categories.exceptions.InvalidCategoryMatchingException;
import io.github.miguelarmasabt.personal.finances.expenses.categories.helper.ExpenseCategoryMonthlyTotalResolver;
import io.github.miguelarmasabt.personal.finances.expenses.categories.mapper.ExpenseCategoryMapper;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.AssignableExpenseCategories;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.CategoryMatch;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.ExpenseCategoryRepository;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.entity.ExpenseCategoryEntity;
import io.github.miguelarmasabt.personal.finances.expenses.categories.service.ExpenseCategoryService;
import io.github.miguelarmasabt.personal.finances.expenses.categories.utils.CategoryName;
import io.github.miguelarmasabt.personal.finances.expenses.categories.utils.ExpenseCategoryMatcher;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseRepository;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryCurrency;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryResponse;
import io.quarkus.mongodb.panache.common.reactive.Panache;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.bson.types.ObjectId;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@ApplicationScoped
@RequiredArgsConstructor
public class ExpenseCategoryServiceImpl implements ExpenseCategoryService {

  private final ExpenseCategoryRepository categoryRepository;
  private final ExpenseCategoryMapper mapper;
  private final ExpenseRepository expenseRepository;
  private final ExpenseCategoryMonthlyTotalResolver monthlyTotalResolver;
  private final CurrencyRepository currencyRepository;

  @Override
  public Uni<List<ExpenseCategoryResponse>> findAllCategories(String ownerId) {
    return categoryRepository.findAllForOwner(ownerId)
        .flatMap(categories -> categories.isEmpty()
            ? Uni.createFrom().item(List.<ExpenseCategoryResponse>of())
            : currencyRepository.findEnabled().flatMap(currencies ->
                withBalances(ownerId, mapCategories(categories, currencies))));
  }

  @Override
  public Uni<AssignableExpenseCategories> findAllAssignableCategories(String ownerId) {
    return Uni.combine().all().unis(categoryRepository.findAllForOwner(ownerId), currencyRepository.findEnabled())
        .asTuple().map(result -> new AssignableExpenseCategories(
            currencyRepository.defaultCurrencyFrom(result.getItem2()).getCode(),
            mapCategories(result.getItem1(), result.getItem2()).stream()
                .filter(ExpenseCategoryMatcher::hasConditions).toList()));
  }

  @Override
  public Uni<ExpenseCategoryResponse> getCategory(String ownerId, String categoryId) {
    return MongoDbUtil.validateAndGetObjectId(categoryId)
        .flatMap(id -> categoryRepository.findForOwner(ownerId, id))
        .flatMap(category -> currencyRepository.findEnabled().flatMap(currencies ->
            withBalance(ownerId, mapper.toCategory(category, resolveCurrency(category.getCurrency(), currencies)))));
  }

  @Override
  public Uni<ExpenseCategoryResponse> createCategory(String ownerId, ExpenseCategoryRequestDto request) {
    ExpenseCategoryEntity category = mapper.toEntity(request);
    prepareCategory(category, ownerId);
    return currencyRepository.findEnabled().flatMap(currencies -> {
      CurrencyEntity currency = resolveCurrency(category.getCurrency(), currencies);
      applyCurrency(category, currency);
      return verifyAvailableName(ownerId, category.getName())
          .chain(() -> categoryRepository.persist(category))
          .map(saved -> mapper.withBalance(mapper.toCategory(saved, currency), BigDecimal.ZERO));
    }).onFailure(this::isDuplicateKey).transform(ignored -> new InvalidCategoryIdentityException());
  }

  @Override
  public Uni<ExpenseCategoryResponse> updateCategory(String ownerId, String categoryId,
      ExpenseCategoryRequestDto request, boolean updateExistingExpenses) {
    return MongoDbUtil.validateAndGetObjectId(categoryId).flatMap(id -> currencyRepository.findEnabled()
        .flatMap(currencies -> Uni.createFrom().deferred(() -> Panache.withTransaction(() ->
            updateCategory(ownerId, id, request, updateExistingExpenses, currencies)))))
        .onFailure(this::isDuplicateKey).transform(ignored -> new InvalidCategoryIdentityException());
  }

  private Uni<ExpenseCategoryResponse> updateCategory(String ownerId, ObjectId categoryId,
      ExpenseCategoryRequestDto request, boolean updateExistingExpenses, List<CurrencyEntity> currencies) {
    return categoryRepository.findForOwner(ownerId, categoryId).flatMap(existing -> {
      ExpenseCategoryEntity candidate = mapper.toEntity(request);
      prepareCategory(candidate, ownerId);
      candidate.setId(categoryId);
      if (Objects.isNull(candidate.getMatching())) {
        candidate.setMatching(existing.getMatching());
      }
      if (Objects.isNull(candidate.getRecipientPatterns())) {
        candidate.setRecipientPatterns(existing.getRecipientPatterns());
      }
      CurrencyEntity currency = resolveCurrency(
          StringUtils.defaultIfBlank(candidate.getCurrency(), existing.getCurrency()), currencies);
      applyCurrency(candidate, currency);

      boolean renamed = !candidate.getName().equals(existing.getName());
      Uni<Void> nameAvailable = renamed ? verifyAvailableName(ownerId, candidate.getName()) : Uni.createFrom().voidItem();
      return nameAvailable.chain(() -> categoryRepository.updateForOwner(candidate))
          .call(_ -> renamed && updateExistingExpenses
              ? expenseRepository.renameCategory(ownerId, categoryId.toHexString(), candidate.getName())
              : Uni.createFrom().voidItem())
          .flatMap(saved -> withBalance(ownerId, mapper.toCategory(saved, currency)));
    });
  }

  @Override
  public Uni<Void> deleteCategory(String ownerId, String categoryId) {
    return MongoDbUtil.validateAndGetObjectId(categoryId)
        .flatMap(id -> categoryRepository.deleteForOwner(ownerId, id));
  }

  private List<ExpenseCategoryResponse> mapCategories(List<ExpenseCategoryEntity> categories,
      List<CurrencyEntity> currencies) {
    return categories.stream()
        .map(category -> mapper.toCategory(category, resolveCurrency(category.getCurrency(), currencies)))
        .toList();
  }

  private Uni<ExpenseCategoryResponse> withBalance(String ownerId, ExpenseCategoryResponse category) {
    return withBalances(ownerId, List.of(category)).map(List::getFirst);
  }

  private Uni<List<ExpenseCategoryResponse>> withBalances(String ownerId, List<ExpenseCategoryResponse> categories) {
    Map<String, ExpenseCategoryCurrency> currenciesById = categories.stream()
        .collect(Collectors.toMap(ExpenseCategoryResponse::getId, ExpenseCategoryResponse::getCurrency));
    return expenseRepository.getCurrentMonthTotalsByCategory(ownerId)
        .flatMap(totals -> monthlyTotalResolver.resolveTotalsInCategoryCurrencies(currenciesById, totals))
        .map(totals -> categories.stream()
            .map(category -> mapper.withBalance(category, totals.getOrDefault(category.getId(), BigDecimal.ZERO)))
            .toList());
  }

  private void prepareCategory(ExpenseCategoryEntity category, String ownerId) {
    category.setOwnerId(ownerId);
    category.setName(CategoryName.normalize(category.getName()));
    if (StringUtils.isBlank(category.getName()) || Objects.isNull(category.getLimit()) || category.getLimit().signum() <= 0) {
      throw new InvalidCategoryIdentityException();
    }
  }

  private Uni<Void> verifyAvailableName(String ownerId, String name) {
    return categoryRepository.nameExistsForOwner(ownerId, name)
        .flatMap(exists -> exists ? Uni.createFrom().failure(new InvalidCategoryIdentityException())
            : Uni.createFrom().voidItem());
  }

  private boolean isDuplicateKey(Throwable failure) {
    return failure instanceof MongoException mongo && mongo.getCode() == 11000;
  }

  private CurrencyEntity resolveCurrency(String code, List<CurrencyEntity> currencies) {
    if (StringUtils.isBlank(code)) {
      return currencyRepository.defaultCurrencyFrom(currencies);
    }
    String normalized = code.trim().toUpperCase(Locale.ROOT);
    return currencies.stream()
        .filter(currency -> normalized.equals(currency.getCode()))
        .findFirst()
        .orElseThrow(() -> new UnsupportedCurrencyCodeException(normalized));
  }

  private void applyCurrency(ExpenseCategoryEntity category, CurrencyEntity currency) {
    category.setCurrency(currency.getCode());
    CategoryMatch matching = category.getMatching();
    if (Objects.nonNull(matching) && !matching.hasValidBounds()) {
      throw new InvalidCategoryMatchingException(category.getName());
    }

    Stream<BigDecimal> thresholds = Optional.ofNullable(matching)
        .map(CategoryMatch::monetaryThresholds)
        .orElseGet(Stream::empty);
    boolean exceedsPrecision = Stream.concat(Stream.of(category.getLimit()), thresholds)
        .map(BigDecimal::stripTrailingZeros)
        .anyMatch(amount -> amount.scale() > currency.getDecimalPrecision());
    if (exceedsPrecision) {
      throw new CurrencyPrecisionExceededException(currency.getCode(), currency.getDecimalPrecision());
    }
  }
}
