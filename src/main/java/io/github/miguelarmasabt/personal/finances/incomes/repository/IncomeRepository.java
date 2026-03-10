package io.github.miguelarmasabt.personal.finances.incomes.repository;

import com.mongodb.client.model.Updates;
import com.mongodb.client.result.UpdateResult;
import com.mongodb.reactivestreams.client.ClientSession;
import io.quarkus.mongodb.panache.common.reactive.Panache;
import io.quarkus.mongodb.reactive.ReactiveMongoCollection;
import io.github.miguelarmasabt.commons.utils.MongoDbUtil;
import io.github.miguelarmasabt.personal.finances.commons.movements.exceptions.TransactionConflictException;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.MovementMongoFilters;
import io.github.miguelarmasabt.personal.finances.incomes.exceptions.IncomeNotFoundException;
import io.github.miguelarmasabt.personal.finances.incomes.mapper.IncomeMapper;
import io.github.miguelarmasabt.personal.finances.incomes.model.IncomeChanges;
import io.quarkus.mongodb.panache.reactive.ReactivePanacheMongoRepository;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import org.bson.conversions.Bson;
import org.bson.types.ObjectId;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@ApplicationScoped
@RequiredArgsConstructor
public class IncomeRepository implements ReactivePanacheMongoRepository<IncomeEntity> {

  private final IncomeMapper mapper;

  public Uni<String> save(String ownerId, IncomeChanges income, String currency) {
    IncomeEntity document = mapper.toEntity(ownerId, income, currency);
    return persist(document)
        .map(IncomeEntity::getId).map(ObjectId::toHexString);
  }

  public Uni<Void> update(String ownerId, String incomeId, IncomeChanges income, String currency) {
    return MongoDbUtil.validateAndGetObjectId(incomeId).flatMap(id -> {
      Bson filter = MovementMongoFilters.editableMovement(ownerId, id);
      List<Bson> patches = changes(income, currency);
      if (patches.isEmpty()) {
        return requireUnlinked(ownerId, id).replaceWithVoid();
      }
      Bson patch = Updates.combine(patches);
      ReactiveMongoCollection<IncomeEntity> collection = mongoCollection();
      ClientSession session = Panache.getCurrentSession();
      Uni<UpdateResult> result = Objects.isNull(session) ? collection.updateOne(filter, patch)
          : collection.updateOne(session, filter, patch);
      return result.flatMap(updated -> updated.getMatchedCount() == 0 ? lockedOrMissing(ownerId, id) : Uni.createFrom().voidItem());
    });
  }

  public Uni<Void> delete(String ownerId, String incomeId) {
    return MongoDbUtil.validateAndGetObjectId(incomeId)
        .flatMap(id -> delete(MovementMongoFilters.editableMovement(ownerId, id))
            .flatMap(deleted -> deleted == 0 ? lockedOrMissing(ownerId, id) : Uni.createFrom().voidItem()));
  }

  private Uni<IncomeEntity> requireUnlinked(String ownerId, ObjectId id) {
    return find(MovementMongoFilters.ownedMovement(ownerId, id)).<IncomeEntity>firstResult()
        .onItem().ifNull().failWith(() -> new IncomeNotFoundException(id.toHexString()))
        .invoke(document -> {
          if (Objects.nonNull(document.getLoanId())) {
            throw new TransactionConflictException();
          }
        });
  }

  private Uni<Void> lockedOrMissing(String ownerId, ObjectId id) {
    return requireUnlinked(ownerId, id).chain(() -> Uni.createFrom().failure(new IncomeNotFoundException(id.toHexString())));
  }

  private static List<Bson> changes(IncomeChanges income, String currency) {
    List<Bson> patches = new ArrayList<>();
    MovementMongoFilters.setIfPresent(patches, "date", income.date());
    MovementMongoFilters.setIfPresent(patches, "currency", currency);
    MovementMongoFilters.setIfPresent(patches, "amount", income.amount());
    MovementMongoFilters.setIfPresent(patches, "incomeType", income.type());
    MovementMongoFilters.setIfPresent(patches, "incomeCadence", Optional.ofNullable(income.cadence()).map(Enum::name).orElse(null));
    MovementMongoFilters.setIfPresent(patches, "detail.comments", income.comments());
    return patches;
  }
}
