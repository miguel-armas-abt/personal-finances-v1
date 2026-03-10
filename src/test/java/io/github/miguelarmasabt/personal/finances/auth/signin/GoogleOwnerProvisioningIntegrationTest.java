package io.github.miguelarmasabt.personal.finances.auth.signin;

import com.mongodb.client.model.Filters;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import io.github.miguelarmasabt.commons.repository.user.UserRepository;
import io.github.miguelarmasabt.commons.repository.user.entity.UserEntity;
import io.github.miguelarmasabt.personal.finances.auth.signin.dto.GoogleIdentity;
import io.github.miguelarmasabt.personal.finances.auth.signin.exceptions.AccountAlreadyExistsException;
import io.github.miguelarmasabt.personal.finances.auth.signin.mapper.SignInMapper;
import io.github.miguelarmasabt.personal.finances.auth.signin.service.GoogleUserProvisioningService;
import io.quarkus.test.junit.QuarkusTest;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import org.bson.BsonType;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@QuarkusTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class GoogleOwnerProvisioningIntegrationTest {

  @Inject
  GoogleUserProvisioningService provisioning;

  @Inject
  SignInMapper mapper;

  @Inject
  UserRepository users;

  @BeforeAll
  void createUserIdentityIndexes() {
    users.mongoCollection().createIndex(Indexes.ascending("googleSub"), new IndexOptions()
        .name("uk_users_google_sub").unique(true).partialFilterExpression(Filters.type("googleSub", BsonType.STRING)))
        .await().indefinitely();
    users.mongoCollection().createIndex(Indexes.ascending("email"), new IndexOptions()
        .name("uk_users_email").unique(true).partialFilterExpression(Filters.type("email", BsonType.STRING)))
        .await().indefinitely();
  }

  @Test
  @DisplayName("Concurrent sign-ins and a changed Google email preserve a single internal owner")
  void givenConcurrentSignIns_WhenGoogleEmailChanges_ThenUseTheSameOwner() {
    String subject = new ObjectId().toHexString();
    GoogleIdentity original = identity(subject, "first-" + subject + "@example.test");
    GoogleIdentity changed = identity(subject, "second-" + subject + "@example.test");
    GoogleIdentity other = identity(new ObjectId().toHexString(), changed.email());
    try {
      List<Uni<UserEntity>> requests = IntStream.range(0, 6)
          .mapToObj(attempt -> provisioning.findOrProvisionGoogleUser(original)).toList();
      List<UserEntity> sessions = Uni.join().all(requests).andFailFast().await().indefinitely();
      ObjectId ownerId = sessions.getFirst().getId();

      assertThat(sessions).extracting(UserEntity::getId).containsOnly(ownerId);
      assertThat(users.count("googleSub", subject).await().indefinitely()).isEqualTo(1L);

      users.updatePreferences(subject, "America/Lima", "PEN", "es").await().indefinitely();
      UserEntity signedIn = provisioning.findOrProvisionGoogleUser(changed).await().indefinitely();

      assertThat(signedIn.getId()).isEqualTo(ownerId);
      assertThat(signedIn.getEmail()).isEqualTo(changed.email());
      assertThat(signedIn.getPreferredCurrency()).isEqualTo("PEN");
      assertThatThrownBy(() -> provisioning.findOrProvisionGoogleUser(other).await().indefinitely())
          .isInstanceOf(AccountAlreadyExistsException.class);
    } finally {
      deleteIdentity(subject);
      deleteIdentity(other.googleSub());
    }
  }

  @Test
  @DisplayName("A restored Google profile keeps its existing BSON ObjectId")
  void givenRestoredUser_WhenSigningIn_ThenKeepExistingOwnerId() {
    ObjectId ownerId = new ObjectId();
    String subject = new ObjectId().toHexString();
    GoogleIdentity identity = identity(subject, subject + "@example.test");
    try {
      UserEntity restored = mapper.toNewUserEntity(identity);
      restored.setId(ownerId);
      users.persist(restored).await().indefinitely();

      assertThat(provisioning.findOrProvisionGoogleUser(identity).await().indefinitely().getId()).isEqualTo(ownerId);
      assertThat(users.count("googleSub", subject).await().indefinitely()).isEqualTo(1L);
    } finally {
      deleteIdentity(subject);
    }
  }

  private void deleteIdentity(String subject) {
    users.delete("googleSub", subject).await().indefinitely();
  }

  private static GoogleIdentity identity(String subject, String email) {
    return new GoogleIdentity(subject, email, "Test account", null);
  }
}
