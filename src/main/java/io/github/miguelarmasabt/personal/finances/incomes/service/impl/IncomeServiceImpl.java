package io.github.miguelarmasabt.personal.finances.incomes.service.impl;

import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.personal.finances.commons.movements.service.MovementCurrencyValidator;
import io.github.miguelarmasabt.personal.finances.incomes.model.IncomeChanges;
import io.github.miguelarmasabt.personal.finances.incomes.repository.IncomeRepository;
import io.github.miguelarmasabt.personal.finances.incomes.service.IncomeService;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;

import java.util.Objects;

@ApplicationScoped
@RequiredArgsConstructor
public class IncomeServiceImpl implements IncomeService {

  private final IncomeRepository repository;
  private final MovementCurrencyValidator validator;

  @Override
  public Uni<String> save(String ownerId, IncomeChanges income) {
    return validator.validate(income.currency(), income.amount())
        .flatMap(currency -> repository.save(ownerId, income, currency.getCode()));
  }

  @Override
  public Uni<Void> update(String ownerId, String incomeId, IncomeChanges income) {
    Uni<String> currency = Objects.isNull(income.currency()) ? Uni.createFrom().nullItem()
        : validator.validate(income.currency(), income.amount()).map(CurrencyEntity::getCode);
    return currency.flatMap(code -> repository.update(ownerId, incomeId, income, code));
  }

  @Override
  public Uni<Void> delete(String ownerId, String incomeId) {
    return repository.delete(ownerId, incomeId);
  }
}
