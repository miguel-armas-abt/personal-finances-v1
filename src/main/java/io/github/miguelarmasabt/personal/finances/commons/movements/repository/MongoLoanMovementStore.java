package io.github.miguelarmasabt.personal.finances.commons.movements.repository;

import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Projections;
import com.mongodb.client.model.Updates;
import com.mongodb.reactivestreams.client.ClientSession;
import io.github.miguelarmasabt.commons.utils.MongoDbUtil;
import io.github.miguelarmasabt.personal.finances.commons.movements.exceptions.MovementNotFoundException;
import io.github.miguelarmasabt.personal.finances.commons.movements.model.LoanMovement;
import io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionDirection;
import io.github.miguelarmasabt.personal.finances.commons.movements.sync.repository.GmailReceiptClaims;
import io.quarkus.mongodb.FindOptions;
import io.smallrye.mutiny.Multi;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseRepository;
import io.github.miguelarmasabt.personal.finances.incomes.repository.IncomeRepository;
import io.quarkus.mongodb.panache.common.reactive.Panache;
import io.quarkus.mongodb.reactive.ReactiveMongoCollection;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.bson.types.Decimal128;
import org.bson.types.ObjectId;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;

@ApplicationScoped
@RequiredArgsConstructor
public class MongoLoanMovementStore implements LoanMovementStore {

  private final ExpenseRepository expenses;
  private final IncomeRepository incomes;
  private final MovementPersistenceMapper mapper;
  private final GmailReceiptClaims claims;

  @Override
  public Uni<MovementSnapshot> findByIdForUser(String ownerId, String movementId) {
    return MongoDbUtil.validateAndGetObjectId(movementId).flatMap(id -> {
      Bson filter = MovementMongoFilters.ownedMovement(ownerId, id);
      return find(filter, TransactionDirection.EXPENSE)
          .onItem().ifNull().switchTo(() -> find(filter, TransactionDirection.INCOME))
          .onItem().ifNull().failWith(() -> new MovementNotFoundException(movementId));
    });
  }

  @Override
  public Uni<MovementSnapshot> insertLoanMovement(MovementSnapshot movement) {
    Uni<?> stored = movement.getDirection() == TransactionDirection.INCOME
        ? incomes.persist(mapper.toIncome(movement)) : expenses.persist(mapper.toExpense(movement));
    return stored.replaceWith(movement);
  }

  @Override
  public Uni<Long> linkLoanMovement(String ownerId, ObjectId movementId, TransactionDirection direction,
      String loanId, LoanMovement movement, String category, String comments) {
    Bson filter = MovementMongoFilters.editableMovement(ownerId, movementId);
    Document fields = new Document("loanId", loanId).append("loanMovement", movement.name());
    if (direction == TransactionDirection.EXPENSE) {
      fields.append("categoryBeforeLoan", "$detail.category")
          .append("categoryIdBeforeLoan", "$detail.categoryId")
          .append("detail.category", new Document("$literal", category))
          .append("detail.categoryId", "$$REMOVE");
    }
    if (Objects.nonNull(comments)) {
      fields.append("detail.comments", comments.isBlank() ? "$$REMOVE" : new Document("$literal", comments));
    }
    List<Bson> changes = List.of(new Document("$set", fields));
    return collection(direction).updateOne(Panache.getCurrentSession(), filter, changes)
        .map(result -> result.getModifiedCount());
  }

  @Override
  public Uni<Void> removeLoanMovements(String ownerId, String loanId, boolean deleteMovements) {
    MovementMongoFilters.validateOwnerId(ownerId);
    Bson filter = Filters.and(Filters.eq("ownerId", ownerId), Filters.eq("loanId", loanId));
    ClientSession session = Panache.getCurrentSession();
    if (deleteMovements) {
      return deleteMovements(ownerId, filter, session, TransactionDirection.EXPENSE)
          .chain(() -> deleteMovements(ownerId, filter, session, TransactionDirection.INCOME));
    }

    Document previousExpenseCategory = new Document("detail.category",
        new Document("$ifNull", List.of("$categoryBeforeLoan", "$$REMOVE")))
        .append("detail.categoryId", new Document("$ifNull", List.of("$categoryIdBeforeLoan", "$$REMOVE")));
    Document source = new Document("$cond",
        List.of(new Document("$eq", List.of("$detail.source", LoanMovement.SOURCE_CODE)), "$$REMOVE", "$detail.source"));
    Bson unsetLink = new Document("$unset", List.of("loanId", "loanMovement"));
    List<Bson> spendChanges = List.of(new Document("$set", previousExpenseCategory.append("detail.source", source)),
        new Document("$unset", List.of("loanId", "loanMovement", "categoryBeforeLoan", "categoryIdBeforeLoan")));
    return collection(TransactionDirection.EXPENSE).updateMany(session, filter, spendChanges)
        .chain(() -> collection(TransactionDirection.INCOME).updateMany(session, filter,
            List.of(new Document("$set", new Document("detail.source", source)), unsetLink)))
        .replaceWithVoid();
  }

  @Override
  public Uni<Long> updateLoanPayment(String ownerId, String loanId, ObjectId movementId, TransactionDirection direction,
      BigDecimal amount, Instant date, String comments) {
    Bson filter = Filters.and(MovementMongoFilters.ownedMovement(ownerId, movementId), Filters.eq("loanId", loanId),
        Filters.eq("loanMovement", LoanMovement.PAYMENT.name()));
    Bson changes = Updates.combine(Updates.set("amount", new Decimal128(amount)), Updates.set("date", Date.from(date)),
        Objects.isNull(comments) ? Updates.unset("detail.comments") : Updates.set("detail.comments", comments));
    return collection(direction).updateOne(Panache.getCurrentSession(), filter, changes)
        .map(result -> result.getMatchedCount());
  }

  private Uni<Void> deleteMovements(String ownerId, Bson filter, ClientSession session,
      TransactionDirection direction) {
    ReactiveMongoCollection<Document> collection = collection(direction);
    Bson receipts = Filters.and(filter, Filters.type("gmailMessageId", org.bson.BsonType.STRING));
    FindOptions projection = new FindOptions().projection(Projections.include("gmailMessageId"));
    return collection.find(session, receipts, projection).map(document -> document.getString("gmailMessageId"))
        .collect().asList()
        .chain(messageIds -> Multi.createFrom().iterable(messageIds)
            .onItem().transformToUniAndConcatenate(messageId -> claims.discard(ownerId, messageId).replaceWith(messageId))
            .collect().last())
        .chain(() -> collection.deleteMany(session, filter))
        .replaceWithVoid();
  }

  private Uni<MovementSnapshot> find(Bson filter, TransactionDirection direction) {
    ReactiveMongoCollection<Document> collection = collection(direction);
    ClientSession session = Panache.getCurrentSession();
    return (Objects.isNull(session) ? collection.find(filter) : collection.find(session, filter))
        .map(document -> mapper.fromBson(document, direction)).toUni();
  }

  private ReactiveMongoCollection<Document> collection(TransactionDirection direction) {
    return direction == TransactionDirection.INCOME ? incomes.mongoCollection().withDocumentClass(Document.class)
        : expenses.mongoCollection().withDocumentClass(Document.class);
  }
}
