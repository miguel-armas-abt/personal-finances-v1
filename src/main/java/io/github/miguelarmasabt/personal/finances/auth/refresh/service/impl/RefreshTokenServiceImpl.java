package io.github.miguelarmasabt.personal.finances.auth.refresh.service.impl;

import io.github.miguelarmasabt.commons.repository.refresh.token.RefreshTokenRepository;
import io.github.miguelarmasabt.commons.repository.refresh.token.entity.RefreshTokenEntity;
import io.github.miguelarmasabt.commons.repository.user.UserRepository;
import io.github.miguelarmasabt.commons.repository.user.entity.UserEntity;
import io.github.miguelarmasabt.personal.finances.auth.refresh.dto.request.RefreshTokenRequestDto;
import io.github.miguelarmasabt.personal.finances.auth.refresh.exceptions.InvalidRefreshTokenException;
import io.github.miguelarmasabt.personal.finances.auth.refresh.service.RefreshTokenService;
import io.github.miguelarmasabt.personal.finances.auth.session.service.SessionService;
import io.github.miguelarmasabt.personal.finances.auth.signin.dto.response.AuthResponse;
import com.mongodb.MongoException;
import io.quarkus.mongodb.panache.common.reactive.Panache;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

@ApplicationScoped
@RequiredArgsConstructor
public class RefreshTokenServiceImpl implements RefreshTokenService {

  private static final int ROTATION_ATTEMPTS = 3;

  private final RefreshTokenRepository refreshTokenRepository;
  private final UserRepository userRepository;
  private final SessionService sessionService;

  @Override
  public Uni<AuthResponse> refreshToken(RefreshTokenRequestDto request) {
    String tokenHash = sessionService.hashRefreshToken(request.getRefreshToken());

    return rotateWithRetry(tokenHash, ROTATION_ATTEMPTS)
        .flatMap(result -> result
            .map(auth -> Uni.createFrom().item(auth))
            .orElseGet(() -> Uni.createFrom().failure(new InvalidRefreshTokenException())));
  }

  private Uni<Optional<AuthResponse>> rotateWithRetry(String tokenHash, int attempts) {
    return Uni.createFrom().deferred(() -> Panache.withTransaction(() ->
            refreshTokenRepository.findByTokenHash(tokenHash)
                .flatMap(token -> token
                    .map(this::refreshToken)
                    .orElseGet(() -> Uni.createFrom().item(Optional.empty())))))
        .onFailure(failure -> attempts > 1 && failure instanceof MongoException mongo
            && mongo.hasErrorLabel(MongoException.TRANSIENT_TRANSACTION_ERROR_LABEL))
        .recoverWithUni(() -> rotateWithRetry(tokenHash, attempts - 1));
  }

  private Uni<Optional<AuthResponse>> refreshToken(RefreshTokenEntity token) {
    Instant now = Instant.now();

    String ownerId = token.getOwnerId();
    if (Objects.isNull(ownerId) || ownerId.isBlank() || Objects.isNull(token.getExpiresAt())
        || !token.getExpiresAt().isAfter(now)) {
      return Uni.createFrom().item(Optional.empty());
    }
    if (Objects.nonNull(token.getRevokedAt())) {
      // Commit the family revocation before rejecting the replay.
      return refreshTokenRepository.revokeFamily(token.getFamilyId(), now)
          .replaceWith(Optional.empty());
    }

    return userRepository.findByGoogleSub(ownerId)
        .flatMap(account -> account
            .filter(UserEntity::isEnabled)
            .map(user -> sessionService.rotateSession(user, token).map(Optional::of))
            .orElseGet(() -> Uni.createFrom().item(Optional.empty())));
  }
}
