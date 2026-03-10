package io.github.miguelarmasabt.personal.finances.expenses.crud.service;

import io.github.miguelarmasabt.personal.finances.expenses.crud.dto.request.ExpenseSaveRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.crud.dto.request.ExpenseUpdateRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseSaveResponseDto;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;


public interface ExpenseService {

  Uni<ExpenseSaveResponseDto> saveExpense(String ownerId, @Valid ExpenseSaveRequestDto saveRequest);

  Uni<Void> updateExpense(String ownerId, String expenseId, @Valid ExpenseUpdateRequestDto updateRequest);

  Uni<Void> deleteExpense(String ownerId, String expenseId);

}
