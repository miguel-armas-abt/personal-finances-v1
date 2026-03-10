package io.github.miguelarmasabt.personal.finances.incomes.service;

import io.github.miguelarmasabt.personal.finances.incomes.model.IncomeChanges;
import io.smallrye.mutiny.Uni;

public interface IncomeService {

  Uni<String> save(String ownerId, IncomeChanges income);

  Uni<Void> update(String ownerId, String incomeId, IncomeChanges income);

  Uni<Void> delete(String ownerId, String incomeId);
}
