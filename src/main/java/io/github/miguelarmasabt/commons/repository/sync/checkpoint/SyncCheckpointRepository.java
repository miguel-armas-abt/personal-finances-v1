package io.github.miguelarmasabt.commons.repository.sync.checkpoint;

import io.github.miguelarmasabt.commons.properties.ApplicationProperties;
import io.github.miguelarmasabt.commons.repository.sync.checkpoint.entity.SyncCheckpointEntity;
import io.github.miguelarmasabt.commons.repository.sync.checkpoint.enums.SyncScope;
import io.github.miguelarmasabt.commons.repository.sync.checkpoint.mapper.SyncCheckpointMapper;
import io.quarkus.mongodb.panache.reactive.ReactivePanacheMongoRepositoryBase;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;

import java.time.Duration;
import java.time.Instant;

@ApplicationScoped
@RequiredArgsConstructor
public class SyncCheckpointRepository implements ReactivePanacheMongoRepositoryBase<SyncCheckpointEntity, ObjectId> {

  private final SyncCheckpointMapper mapper;
  private final ApplicationProperties properties;

  public Uni<Void> updateByOwnerId(String ownerId,
                                    SyncScope scope,
                                    Instant checkpointAt) {
    return findByOwnerIdAndScope(ownerId, scope)
        .onItem().ifNotNull().transformToUni(existing -> {
          existing.setCheckpointAt(checkpointAt);
          return persistOrUpdate(existing);
        })
        .onItem().ifNull().switchTo(() -> {
          SyncCheckpointEntity entity = mapper.toEntity(ownerId, scope, checkpointAt);
          return persist(entity);
        })
        .replaceWithVoid();
  }

  public Uni<SyncCheckpointEntity> findOrPersist(String ownerId,
                                                 SyncScope scope) {
    return findByOwnerIdAndScope(ownerId, scope)
        .onItem().ifNotNull().transformToUni(checkpoint -> Uni.createFrom().item(checkpoint))
        .onItem().ifNull().switchTo(() -> {
          long lookbackDays = properties.business().expenses().sync().initialCheckpointLookbackDays();
          SyncCheckpointEntity entity = mapper.toEntity(ownerId, scope, Instant.now().minus(Duration.ofDays(lookbackDays)));
          return persist(entity);
        });
  }

  private Uni<SyncCheckpointEntity> findByOwnerIdAndScope(String ownerId,
                                                           SyncScope scope) {
    return find("ownerId = ?1 and scope = ?2", ownerId, scope.name())
        .firstResult();
  }


}
