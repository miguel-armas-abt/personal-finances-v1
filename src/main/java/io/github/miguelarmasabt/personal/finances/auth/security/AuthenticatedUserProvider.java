package io.github.miguelarmasabt.personal.finances.auth.security;

import io.github.miguelarmasabt.commons.exceptions.OwnerIdRequiredException;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.eclipse.microprofile.jwt.JsonWebToken;

import java.util.Objects;

@ApplicationScoped
@RequiredArgsConstructor
public class AuthenticatedUserProvider {

  private final JsonWebToken jwt;

  public String userId() {
    String subject = jwt.getSubject();
    if (Objects.isNull(subject) || !ObjectId.isValid(subject)) {
      throw new OwnerIdRequiredException();
    }
    return new ObjectId(subject).toHexString();
  }
}
