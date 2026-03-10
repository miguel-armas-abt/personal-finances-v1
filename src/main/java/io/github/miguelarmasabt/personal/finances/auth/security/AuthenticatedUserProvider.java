package io.github.miguelarmasabt.personal.finances.auth.security;

import io.github.miguelarmasabt.personal.finances.auth.session.exceptions.InvalidAccessTokenIdentityException;
import io.github.miguelarmasabt.personal.finances.auth.session.mapper.JwtTokenMapper;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import org.eclipse.microprofile.jwt.JsonWebToken;

import java.util.Objects;

@ApplicationScoped
@RequiredArgsConstructor
public class AuthenticatedUserProvider {

  private final JsonWebToken jwt;

  public String userId() {
    String subject = jwt.getSubject();
    if (Objects.isNull(subject) || subject.isBlank() || !subject.equals(jwt.getClaim(JwtTokenMapper.GOOGLE_SUB_CLAIM))) {
      throw new InvalidAccessTokenIdentityException();
    }
    return subject;
  }
}
