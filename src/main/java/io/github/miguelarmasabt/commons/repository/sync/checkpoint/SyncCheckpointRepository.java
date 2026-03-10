package io.github.miguelarmasabt.commons.repository.sync.checkpoint;

import com.mongodb.MongoException;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.UpdateOptions;
import com.mongodb.client.model.Updates;
import io.github.miguelarmasabt.commons.properties.ApplicationProperties;
import io.github.miguelarmasabt.commons.repository.sync.checkpoint.entity.SyncCheckpointEntity;
import io.github.miguelarmasabt.commons.repository.sync.checkpoint.enums.SyncScope;
import io.quarkus.mongodb.panache.reactive.ReactivePanacheMongoRepositoryBase;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import org.bson.conversions.Bson;
import org.bson.types.ObjectId;

import java.time.Duration;
import java.time.Instant;

@ApplicationScoped
@RequiredArgsConstructor
public class SyncCheckpointRepository implements ReactivePanacheMongoRepositoryBase<SyncCheckpointEntity, ObjectId> {

  private static final int DUPLICATE_KEY = 11000;
  private final ApplicationProperties properties;

  public Uni<Void> advance(String ownerId, SyncScope scope, String bankCode, Instant checkpointAt) {
    Bson filter = bankCheckpoint(ownerId, scope, bankCode);
    Bson change = Updates.max("checkpointAt", checkpointAt);
    return Uni.createFrom().deferred(() -> mongoCollection().updateOne(filter, change, new UpdateOptions().upsert(true)))
        .onFailure(error -> error instanceof MongoException mongo && mongo.getCode() == DUPLICATE_KEY)
        .retry().atMost(2)
        .replaceWithVoid();
  }

  public Uni<Instant> findStart(String ownerId, SyncScope scope, String bankCode) {
    return find(bankCheckpoint(ownerId, scope, bankCode)).firstResultOptional()
        .map(checkpoint -> checkpoint.map(SyncCheckpointEntity::getCheckpointAt).orElseGet(() -> {
          long lookbackDays = properties.business().expenses().sync().initialCheckpointLookbackDays();
          return Instant.now().minus(Duration.ofDays(lookbackDays));
        }));
  }

  private static Bson bankCheckpoint(String ownerId, SyncScope scope, String bankCode) {
    return Filters.and(Filters.eq("ownerId", ownerId), Filters.eq("scope", scope.name()),
        Filters.eq("bankCode", bankCode));
  }
}
