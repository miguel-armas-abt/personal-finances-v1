package io.github.miguelarmasabt.personal.finances.expenses.crud.service.impl;

import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseRepository;
import io.github.miguelarmasabt.personal.finances.commons.movements.service.MovementCurrencyValidator;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.ExpenseCategoryRepository;
import io.github.miguelarmasabt.personal.finances.expenses.crud.dto.request.ExpenseSaveRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.crud.dto.request.ExpenseUpdateRequestDto;
import io.github.miguelarmasabt.personal.finances.commons.movements.exceptions.TransactionConflictException;
import io.github.miguelarmasabt.personal.finances.expenses.crud.mapper.ExpenseSaveMapper;
import io.github.miguelarmasabt.personal.finances.expenses.crud.mapper.ExpenseUpdateMapper;
import io.github.miguelarmasabt.personal.finances.expenses.crud.service.ExpenseService;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseSaveResponseDto;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;

import java.util.Objects;

@ApplicationScoped
@RequiredArgsConstructor
public class ExpenseServiceImpl implements ExpenseService {

  private final ExpenseRepository repository;
  private final ExpenseSaveMapper saveMapper;
  private final ExpenseUpdateMapper updateMapper;
  private final MovementCurrencyValidator currencyValidator;
  private final ExpenseCategoryRepository categoryRepository;

  @Override
  public Uni<ExpenseSaveResponseDto> saveExpense(String ownerId, ExpenseSaveRequestDto request) {
    return currencyValidator.validate(request.getCurrency(), request.getAmount())
        .flatMap(currency -> categoryRepository.findCatalog(ownerId)
            .map(catalog -> saveMapper.toExpense(ownerId, request, currency.getCode(), catalog)))
        .flatMap(repository::save)
        .map(saveMapper::toResponse);
  }

  @Override
  public Uni<Void> updateExpense(String ownerId, String expenseId, ExpenseUpdateRequestDto request) {
    Uni<String> currency = Objects.isNull(request.getCurrency()) ? Uni.createFrom().nullItem()
        : currencyValidator.validate(request.getCurrency(), request.getAmount()).map(value -> value.getCode());
    return currency.flatMap(code -> Uni.combine().all().unis(
            repository.findByIdForUser(ownerId, expenseId), categoryRepository.findCatalog(ownerId)).asTuple()
        .flatMap(found -> {
          if (Objects.nonNull(found.getItem1().getLoanId())) {
            throw new TransactionConflictException();
          }
          return repository.updateById(expenseId,
              updateMapper.toExpense(ownerId, request, code, found.getItem1(), found.getItem2()));
        }));
  }

  @Override
  public Uni<Void> deleteExpense(String ownerId, String expenseId) {
    return repository.deleteByIdForUser(ownerId, expenseId);
  }

}
