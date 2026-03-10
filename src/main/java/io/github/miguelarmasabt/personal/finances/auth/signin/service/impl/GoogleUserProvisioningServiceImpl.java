package io.github.miguelarmasabt.personal.finances.auth.signin.service.impl;

import com.mongodb.ErrorCategory;
import com.mongodb.MongoException;
import io.github.miguelarmasabt.commons.repository.user.UserRepository;
import io.github.miguelarmasabt.commons.repository.user.entity.UserEntity;
import io.github.miguelarmasabt.personal.finances.auth.signin.dto.GoogleIdentity;
import io.github.miguelarmasabt.personal.finances.auth.signin.exceptions.AccountAlreadyExistsException;
import io.github.miguelarmasabt.personal.finances.auth.signin.mapper.SignInMapper;
import io.github.miguelarmasabt.personal.finances.auth.signin.service.GoogleUserProvisioningService;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;

@ApplicationScoped
@RequiredArgsConstructor
public class GoogleUserProvisioningServiceImpl implements GoogleUserProvisioningService {

  private final UserRepository userRepository;
  private final SignInMapper signInMapper;

  @Override
  public Uni<UserEntity> findOrProvisionGoogleUser(GoogleIdentity identity) {
    return userRepository.findByGoogleSub(identity.googleSub())
        .flatMap(existing -> existing
            .map(user -> syncGoogleProfile(user, identity))
            .orElseGet(() -> provision(identity)));
  }

  private Uni<UserEntity> syncGoogleProfile(UserEntity user, GoogleIdentity identity) {
    return signInMapper.syncGoogleProfile(user, identity)
        ? userRepository.updateGoogleProfile(user)
            .onFailure(this::isDuplicateKey)
            .transform(failure -> new AccountAlreadyExistsException(identity.email()))
        : Uni.createFrom().item(user);
  }

  private Uni<UserEntity> provision(GoogleIdentity identity) {
    return userRepository.findByEmail(identity.email()).flatMap(existing -> existing
        .map(user -> identity.googleSub().equals(user.getGoogleSub())
            ? syncGoogleProfile(user, identity) : emailConflict(identity))
        .orElseGet(() -> userRepository.persist(signInMapper.toNewUserEntity(identity))
            .onFailure(this::isDuplicateKey)
            .recoverWithUni(failure -> userRepository.findByGoogleSub(identity.googleSub())
                .flatMap(concurrent -> concurrent
                    .map(user -> syncGoogleProfile(user, identity))
                    .orElseGet(() -> emailConflict(identity))))));
  }

  private Uni<UserEntity> emailConflict(GoogleIdentity identity) {
    return Uni.createFrom().failure(new AccountAlreadyExistsException(identity.email()));
  }

  private boolean isDuplicateKey(Throwable failure) {
    return failure instanceof MongoException exception
        && ErrorCategory.fromErrorCode(exception.getCode()) == ErrorCategory.DUPLICATE_KEY;
  }
}
