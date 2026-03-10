package io.github.miguelarmasabt.personal.finances.commons.movements;

import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementSummary;
import io.github.miguelarmasabt.commons.utils.DateUtil;
import io.github.miguelarmasabt.personal.finances.auth.security.AuthenticatedUserProvider;
import io.github.miguelarmasabt.personal.finances.commons.movements.dto.params.MovementSearchParams;
import io.github.miguelarmasabt.personal.finances.commons.movements.mapper.MovementSearchMapper;
import io.github.miguelarmasabt.personal.finances.commons.movements.service.MovementQueries;
import io.github.miguelarmasabt.personal.finances.commons.movements.sync.service.GmailMovementSyncService;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.MovementsResource;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementSearchResponseDto;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.TransactionScope;
import io.quarkus.security.Authenticated;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Response;
import lombok.RequiredArgsConstructor;
import org.jboss.resteasy.reactive.server.Cancellable;

import java.util.Objects;
import java.util.concurrent.CompletionStage;

@ApplicationScoped
@Authenticated
@RequiredArgsConstructor
public class MovementRestService implements MovementsResource {

  private final AuthenticatedUserProvider authenticatedUser;
  private final MovementSearchMapper searchMapper;
  private final MovementQueries movementQueries;
  private final GmailMovementSyncService syncService;

  @Override
  public CompletionStage<MovementSearchResponseDto> searchMovements(
      String authorization,
      String callerName,
      String traceParent,
      String recipient,
      String text,
      String categoryId,
      String currency,
      String from,
      String to,
      Boolean includeUndated,
      String encodedCursor, TransactionScope direction) {

    String ownerId = authenticatedUser.userId();
    MovementSearchParams params = searchMapper.toSearchParams(
        recipient, text, categoryId, currency, from, to, encodedCursor, includeUndated, direction);
    return movementQueries.searchMovementsByCursorPagination(ownerId, params)
        .subscribeAsCompletionStage();
  }

  @Override
  public CompletionStage<MovementSummary> getMovementSummary(String authorization, String callerName,
      String traceParent, String from, String to, String targetCurrency) {
    return movementQueries.getMovementSummary(authenticatedUser.userId(), DateUtil.toInstantAtTime(from),
        DateUtil.toInstantAtTime(to), targetCurrency).subscribeAsCompletionStage();
  }

  @Override
  @Cancellable(false)
  public CompletionStage<Response> syncMovements(
      String authorization,
      String gmailAccessToken,
      String callerName,
      String traceParent) {

    String ownerId = authenticatedUser.userId();
    return syncService.syncMovements(ownerId)
        .map(response -> Objects.isNull(response.getGmailMessageIds()) || response.getGmailMessageIds().isEmpty()
            ? Response.noContent().build()
            : Response.ok(response).build())
        .subscribeAsCompletionStage();
  }

}
