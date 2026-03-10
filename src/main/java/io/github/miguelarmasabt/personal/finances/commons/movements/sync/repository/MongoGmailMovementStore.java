package io.github.miguelarmasabt.personal.finances.commons.movements.sync.repository;

import io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionDirection;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.GmailMovementStore;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.MovementPersistenceMapper;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.MovementSnapshot;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseRepository;
import io.github.miguelarmasabt.personal.finances.incomes.repository.IncomeRepository;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;

import java.util.List;
import java.util.Optional;
import java.util.Set;

@ApplicationScoped
@RequiredArgsConstructor
public class MongoGmailMovementStore implements GmailMovementStore {

  private final GmailReceiptClaims claims;
  private final ExpenseRepository expenses;
  private final IncomeRepository incomes;
  private final MovementPersistenceMapper mapper;

  @Override
  public Uni<Set<String>> existsGmailMessages(String ownerId, List<String> gmailMessageIds) {
    return claims.existing(ownerId, gmailMessageIds);
  }

  @Override
  public Uni<List<String>> saveNewGmailMovements(String ownerId, List<MovementSnapshot> movements) {
    return Multi.createFrom().iterable(movements)
        .onItem().transformToUniAndConcatenate(movement -> claims.persistIfNew(ownerId, movement.getGmailMessageId(),
            () -> persist(movement)).map(saved -> saved.map(value -> movement.getGmailMessageId())))
        .select().where(Optional::isPresent).map(Optional::orElseThrow)
        .collect().asList();
  }

  private Uni<?> persist(MovementSnapshot movement) {
    return movement.getDirection() == TransactionDirection.INCOME
        ? incomes.persist(mapper.toIncome(movement)) : expenses.persist(mapper.toExpense(movement));
  }
}
