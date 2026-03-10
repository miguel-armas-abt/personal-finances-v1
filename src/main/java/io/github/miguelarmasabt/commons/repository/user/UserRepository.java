package io.github.miguelarmasabt.commons.repository.user;

import com.mongodb.client.model.Filters;
import com.mongodb.client.model.FindOneAndUpdateOptions;
import com.mongodb.client.model.ReturnDocument;
import com.mongodb.client.model.Updates;
import io.github.miguelarmasabt.commons.repository.user.entity.UserEntity;
import io.quarkus.mongodb.panache.reactive.ReactivePanacheMongoRepositoryBase;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import org.bson.conversions.Bson;
import org.bson.types.ObjectId;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@ApplicationScoped
@RequiredArgsConstructor
public class UserRepository implements ReactivePanacheMongoRepositoryBase<UserEntity, ObjectId> {

  public Uni<Optional<UserEntity>> findByGoogleSub(String googleSub) {
    return find("googleSub", googleSub).firstResultOptional();
  }

  public Uni<Optional<UserEntity>> findByEmail(String email) {
    return find("email", email).firstResultOptional();
  }

  public Uni<Optional<UserEntity>> updatePreferences(String googleSub, String timeZone, String currency,
      String language) {
    List<Bson> changes = new ArrayList<>();
    if (Objects.nonNull(timeZone)) {
      changes.add(Updates.set("preferredTimeZone", timeZone));
    }
    if (Objects.nonNull(currency)) {
      changes.add(Updates.set("preferredCurrency", currency));
    }
    if (Objects.nonNull(language)) {
      changes.add(Updates.set("preferredLanguage", language));
    }
    if (changes.isEmpty()) {
      return findByGoogleSub(googleSub);
    }
    changes.add(Updates.set("updatedAt", Instant.now()));
    return mongoCollection().findOneAndUpdate(Filters.eq("googleSub", googleSub), Updates.combine(changes),
        new FindOneAndUpdateOptions().returnDocument(ReturnDocument.AFTER)).map(Optional::ofNullable);
  }

  public Uni<Optional<UserEntity>> updateSyncBanks(String googleSub, Set<String> bankCodes) {
    Bson changes = Updates.combine(Updates.set("syncBankCodes", bankCodes.stream().sorted().toList()),
        Updates.set("updatedAt", Instant.now()));
    return mongoCollection().findOneAndUpdate(Filters.eq("googleSub", googleSub), changes,
        new FindOneAndUpdateOptions().returnDocument(ReturnDocument.AFTER)).map(Optional::ofNullable);
  }

  public Uni<UserEntity> updateGoogleProfile(UserEntity user) {
    Bson changes = Updates.combine(Updates.set("email", user.getEmail()), Updates.set("fullName", user.getFullName()),
        Updates.set("pictureUrl", user.getPictureUrl()), Updates.set("updatedAt", user.getUpdatedAt()));
    return update(changes).where(Filters.eq("_id", user.getId())).replaceWith(user);
  }

}
