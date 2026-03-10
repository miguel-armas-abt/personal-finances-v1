package io.github.miguelarmasabt.commons.repository.refresh.token;

import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Updates;
import io.github.miguelarmasabt.commons.repository.refresh.token.entity.RefreshTokenEntity;
import io.quarkus.mongodb.panache.common.reactive.Panache;
import io.quarkus.mongodb.panache.reactive.ReactivePanacheMongoRepositoryBase;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;

import java.time.Instant;
import java.util.Optional;

@ApplicationScoped
@RequiredArgsConstructor
public class RefreshTokenRepository implements ReactivePanacheMongoRepositoryBase<RefreshTokenEntity, ObjectId> {

  public Uni<Optional<RefreshTokenEntity>> findByTokenHash(String tokenHash) {
    return find("tokenHash", tokenHash).firstResultOptional();
  }

  public Uni<Long> revokeFamily(String familyId, Instant revokedAt) {
    return mongoCollection().updateMany(Panache.getCurrentSession(),
        Filters.and(Filters.eq("familyId", familyId), Filters.eq("revokedAt", null)),
        Updates.set("revokedAt", revokedAt))
        .map(result -> result.getModifiedCount());
  }

  public Uni<Boolean> retire(ObjectId id, ObjectId replacement, Instant usedAt) {
    return mongoCollection().updateOne(Panache.getCurrentSession(),
        Filters.and(Filters.eq("_id", id), Filters.eq("revokedAt", null), Filters.gt("expiresAt", usedAt)),
        Updates.combine(Updates.set("revokedAt", usedAt), Updates.set("lastUsedAt", usedAt),
            Updates.set("replacedByTokenId", replacement)))
        .map(result -> result.getModifiedCount() == 1);
  }
}
