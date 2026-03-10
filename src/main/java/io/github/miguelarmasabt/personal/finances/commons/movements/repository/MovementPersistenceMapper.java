package io.github.miguelarmasabt.personal.finances.commons.movements.repository;

import io.github.miguelarmasabt.personal.finances.commons.movements.model.LoanMovement;
import io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionDirection;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseEntity;
import io.github.miguelarmasabt.personal.finances.incomes.model.IncomeCadence;
import io.github.miguelarmasabt.personal.finances.incomes.repository.IncomeEntity;
import jakarta.enterprise.context.ApplicationScoped;
import org.bson.Document;

import java.math.BigDecimal;
import java.util.Date;
import java.util.Optional;

@ApplicationScoped
public class MovementPersistenceMapper {

  public MovementSnapshot fromBson(Document document) {
    return fromBson(document, TransactionDirection.valueOf(document.getString("direction")));
  }

  public MovementSnapshot fromBson(Document document, TransactionDirection direction) {
    MovementSnapshot.Detail detail = Optional.ofNullable(document.get("detail", Document.class))
        .map(values -> new MovementSnapshot.Detail(values.getString("category"), values.getString("categoryId"),
            values.getString("comments"), values.getString("recipient"), values.getString("source")))
        .orElse(null);
    return new MovementSnapshot(document.getObjectId("_id"), document.getString("ownerId"),
        document.getString("gmailMessageId"), Optional.ofNullable(document.getDate("date")).map(Date::toInstant).orElse(null),
        detail, document.getString("currency"), new BigDecimal(document.get("amount").toString()),
        direction, document.getString("incomeType"),
        Optional.ofNullable(document.getString("incomeCadence")).map(IncomeCadence::valueOf).orElse(null),
        document.getString("loanId"),
        Optional.ofNullable(document.getString("loanMovement")).map(LoanMovement::valueOf).orElse(null));
  }

  public ExpenseEntity toExpense(MovementSnapshot movement) {
    ExpenseEntity.Detail detail = Optional.ofNullable(movement.getDetail())
        .map(values -> new ExpenseEntity.Detail(values.getCategory(), values.getCategoryId(), values.getComments(),
            values.getRecipient(), values.getSource())).orElse(null);
    return new ExpenseEntity(movement.getId(), movement.getOwnerId(), movement.getGmailMessageId(), movement.getDate(),
        detail, movement.getCurrency(), movement.getAmount(), movement.getLoanId(), movement.getLoanMovement());
  }

  public IncomeEntity toIncome(MovementSnapshot movement) {
    IncomeEntity.Detail detail = Optional.ofNullable(movement.getDetail())
        .map(values -> new IncomeEntity.Detail(values.getComments(), values.getRecipient(), values.getSource()))
        .orElse(null);
    return new IncomeEntity(movement.getId(), movement.getOwnerId(), movement.getGmailMessageId(), movement.getDate(),
        detail, movement.getCurrency(), movement.getAmount(), movement.getIncomeType(), movement.getIncomeCadence(),
        movement.getLoanId(), movement.getLoanMovement());
  }
}
