package io.github.miguelarmasabt.personal.finances.commons.movements.sync.repository;

import com.mongodb.MongoException;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Projections;
import com.mongodb.reactivestreams.client.ClientSession;
import com.mongodb.client.model.FindOneAndUpdateOptions;
import com.mongodb.client.model.ReturnDocument;
import com.mongodb.client.model.UpdateOptions;
import com.mongodb.client.model.Updates;
import io.github.miguelarmasabt.personal.finances.commons.movements.sync.exceptions.DuplicateGmailMovementException;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.MovementMongoFilters;
import io.quarkus.mongodb.panache.common.reactive.Panache;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseEntity;
import io.github.miguelarmasabt.personal.finances.incomes.repository.IncomeEntity;
import io.quarkus.mongodb.FindOptions;
import io.quarkus.mongodb.reactive.ReactiveMongoClient;
import io.quarkus.mongodb.reactive.ReactiveMongoCollection;
import io.quarkus.mongodb.reactive.ReactiveMongoDatabase;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

@ApplicationScoped
public class GmailReceiptClaims {

  private static final String COLLECTION = "gmail_movement_imports";
  private static final int MAX_RETRIES = 3;
  private static final int DUPLICATE_KEY = 11000;
  private final ReactiveMongoCollection<Document> claims;
  private final ReactiveMongoCollection<Document> expenses;
  private final ReactiveMongoCollection<Document> incomes;

  public GmailReceiptClaims(ReactiveMongoClient client, @ConfigProperty(name = "quarkus.mongodb.database") String database) {
    ReactiveMongoDatabase store = client.getDatabase(database);
    claims = store.getCollection(COLLECTION);
    expenses = store.getCollection(ExpenseEntity.COLLECTION);
    incomes = store.getCollection(IncomeEntity.COLLECTION);
  }

  public Uni<Set<String>> existing(String ownerId, List<String> gmailMessageIds) {
    MovementMongoFilters.validateOwnerId(ownerId);
    if (gmailMessageIds.isEmpty()) {
      return Uni.createFrom().item(Set.of());
    }
    Bson filter = Filters.and(Filters.eq("ownerId", ownerId), Filters.in("gmailMessageId", gmailMessageIds));
    List<Document> ids = gmailMessageIds.stream().map(messageId -> key(ownerId, messageId)).toList();
    Bson discarded = Filters.and(Filters.in("_id", ids), Filters.eq("discarded", true));
    Uni<List<String>> discardedIds = claims.find(discarded, new FindOptions().projection(Projections.include("_id")))
        .map(document -> document.get("_id", Document.class).getString("gmailMessageId")).collect().asList();
    return Uni.combine().all().unis(existingIn(expenses, filter), existingIn(incomes, filter), discardedIds)
        .with((spent, received, removed) -> {
          Set<String> existing = new HashSet<>(spent);
          existing.addAll(received);
          existing.addAll(removed);
          return Set.copyOf(existing);
        });
  }

  private Uni<List<String>> existingIn(ReactiveMongoCollection<Document> collection, Bson filter) {
    return collection.find(filter, new FindOptions().projection(Projections.include("gmailMessageId")))
        .map(document -> document.getString("gmailMessageId")).collect().asList();
  }

  public Uni<Void> discard(String ownerId, String messageId) {
    return claims.updateOne(Panache.getCurrentSession(), Filters.eq("_id", key(ownerId, messageId)),
        Updates.set("discarded", true), new UpdateOptions().upsert(true)).replaceWithVoid();
  }

  public <T> Uni<T> persistWithClaim(String ownerId, String messageId, Supplier<Uni<T>> persist) {
    MovementMongoFilters.validateOwnerId(ownerId);
    if (Objects.isNull(messageId) || messageId.isBlank()) {
      return persist.get();
    }
    return persistIfNew(ownerId, messageId, persist).flatMap(result -> result
        .map(value -> Uni.createFrom().item(value))
        .orElseGet(() -> Uni.createFrom().failure(new DuplicateGmailMovementException())));
  }

  public <T> Uni<Optional<T>> persistIfNew(String ownerId, String messageId, Supplier<Uni<T>> persist) {
    MovementMongoFilters.validateOwnerId(ownerId);
    Bson movement = Filters.and(Filters.eq("ownerId", ownerId), Filters.eq("gmailMessageId", messageId));
    Supplier<Uni<Optional<T>>> work = () -> {
      ClientSession session = Panache.getCurrentSession();
      // A write on the same claim serializes this check across both collections.
      return claims.findOneAndUpdate(session, Filters.eq("_id", key(ownerId, messageId)),
              Updates.inc("revision", 1), new FindOneAndUpdateOptions().upsert(true).returnDocument(ReturnDocument.AFTER))
          .chain(claim -> Boolean.TRUE.equals(claim.getBoolean("discarded"))
              ? Uni.createFrom().item(true) : expenses.countDocuments(session, movement)
                  .chain(spent -> spent > 0 ? Uni.createFrom().item(true) : incomes.countDocuments(session, movement)
                      .map(received -> received > 0)))
          .chain(existing -> existing ? Uni.createFrom().item(Optional.empty()) : persist.get().map(Optional::of));
    };
    return Objects.nonNull(Panache.getCurrentSession()) ? work.get() : transact(work, MAX_RETRIES);
  }

  private static <T> Uni<T> transact(Supplier<Uni<T>> work, int remaining) {
    return Uni.createFrom().deferred(() -> Panache.withTransaction(work))
        .onFailure(failure -> remaining > 0 && failure instanceof MongoException mongo
            && (mongo.hasErrorLabel(MongoException.TRANSIENT_TRANSACTION_ERROR_LABEL) || mongo.getCode() == DUPLICATE_KEY))
        .recoverWithUni(failure -> transact(work, remaining - 1));
  }

  private static Document key(String ownerId, String messageId) {
    return new Document("ownerId", ownerId).append("gmailMessageId", messageId);
  }
}
