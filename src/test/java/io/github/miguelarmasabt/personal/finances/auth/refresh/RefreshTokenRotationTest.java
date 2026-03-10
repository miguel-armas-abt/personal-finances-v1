package io.github.miguelarmasabt.personal.finances.auth.refresh;

import io.github.miguelarmasabt.commons.repository.refresh.token.RefreshTokenRepository;
import io.github.miguelarmasabt.commons.repository.user.UserRepository;
import io.github.miguelarmasabt.commons.repository.user.entity.UserEntity;
import io.github.miguelarmasabt.commons.repository.user.enums.AuthProvider;
import io.github.miguelarmasabt.personal.finances.auth.session.service.SessionService;
import io.github.miguelarmasabt.personal.finances.auth.signin.dto.response.AuthResponse;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseEntity;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseRepository;
import io.quarkus.test.junit.QuarkusTest;
import io.smallrye.jwt.build.Jwt;
import io.restassured.response.ValidatableResponse;
import jakarta.inject.Inject;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;

@QuarkusTest
class RefreshTokenRotationTest {

  private static final Duration WAIT = Duration.ofSeconds(10);

  @Inject
  SessionService sessions;
  @Inject
  RefreshTokenRepository tokens;
  @Inject
  UserRepository users;
  @Inject
  ExpenseRepository expenses;

  @Test
  void givenTwoSignIns_whenAnOlderTokenIsReplayed_thenOnlyItsFamilyIsRevoked() {
    UserEntity user = new UserEntity();
    user.setId(new ObjectId());
    user.setEmail("rotation@example.invalid");
    user.setFullName("Session Rotation");
    user.setGoogleSub("106114000000000000001");
    user.setPreferredLanguage("es");
    user.setAuthProvider(AuthProvider.GOOGLE);
    users.persist(user).await().atMost(WAIT);

    try {
      AuthResponse firstDevice = sessions.issueSession(user).await().atMost(WAIT);
      AuthResponse secondDevice = sessions.issueSession(user).await().atMost(WAIT);
      String first = firstDevice.getRefreshToken();
      String otherDevice = secondDevice.getRefreshToken();
      assertThat(firstDevice.getUser().getId()).isEqualTo(user.getGoogleSub());
      ExpenseEntity expense = new ExpenseEntity(new ObjectId(), user.getGoogleSub(), null,
          Instant.parse("2026-06-01T12:00:00Z"), null, "PEN", BigDecimal.TEN, null, null);
      ExpenseEntity otherExpense = new ExpenseEntity(new ObjectId(), "106114000000000000002", null,
          expense.getDate(), null, "PEN", BigDecimal.ONE, null, null);
      expenses.persist(List.of(expense, otherExpense)).await().atMost(WAIT);
      try {
        for (AuthResponse session : List.of(firstDevice, secondDevice)) {
          authenticatedGet(session.getAccessToken(), "/personal-finances/preferences")
              .statusCode(200).body("language", equalTo("es"));
          authenticatedGet(session.getAccessToken(), "/movements").statusCode(200)
              .body("movements", hasSize(1)).body("movements[0].id", equalTo(expense.getId().toHexString()));
        }
        authenticatedGet(Jwt.subject(user.getId().toHexString()).sign(), "/personal-finances/preferences")
            .statusCode(401);
      } finally {
        expenses.deleteById(expense.getId()).await().atMost(WAIT);
        expenses.deleteById(otherExpense.getId()).await().atMost(WAIT);
      }
      String renewed = refresh(first, 200);
      assertThat(renewed).isNotBlank().isNotEqualTo(first);

      refresh(first, 401);
      refresh(renewed, 401);
      String otherReplacement = refresh(otherDevice, 200);
      assertThat(otherReplacement).isNotBlank();

      CompletableFuture<Integer> firstRotation = CompletableFuture.supplyAsync(() ->
          requestRefresh(otherReplacement).extract().statusCode());
      CompletableFuture<Integer> secondRotation = CompletableFuture.supplyAsync(() ->
          requestRefresh(otherReplacement).extract().statusCode());
      CompletableFuture.allOf(firstRotation, secondRotation).orTimeout(20, TimeUnit.SECONDS).join();

      assertThat(java.util.List.of(firstRotation.join(), secondRotation.join()))
          .containsExactlyInAnyOrder(200, 401);
    } finally {
      tokens.delete("ownerId", user.getGoogleSub()).await().atMost(WAIT);
      users.deleteById(user.getId()).await().atMost(WAIT);
    }
  }

  private ValidatableResponse authenticatedGet(String token, String resource) {
    return given().auth().oauth2(token)
        .header("caller-name", "auth-test")
        .header("trace-parent", "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01")
        .get(resource).then();
  }

  private String refresh(String token, int expected) {
    return requestRefresh(token).statusCode(expected).extract().path("refreshToken");
  }

  private ValidatableResponse requestRefresh(String token) {
    return given().contentType("application/json")
        .header("caller-name", "auth-test")
        .header("trace-parent", "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01")
        .body(Map.of("refreshToken", token))
        .post("/auth/refresh").then();
  }
}
