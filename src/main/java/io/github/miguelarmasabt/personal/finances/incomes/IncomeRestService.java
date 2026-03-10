package io.github.miguelarmasabt.personal.finances.incomes;

import io.github.miguelarmasabt.personal.finances.auth.security.AuthenticatedUserProvider;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.IncomesResource;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.IncomeSaveRequest;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.IncomeUpdateRequest;
import io.github.miguelarmasabt.personal.finances.incomes.mapper.IncomeMapper;
import io.github.miguelarmasabt.personal.finances.incomes.service.IncomeService;
import io.quarkus.security.Authenticated;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Response;
import lombok.RequiredArgsConstructor;

import java.net.URI;
import java.util.concurrent.CompletionStage;

@Authenticated
@ApplicationScoped
@RequiredArgsConstructor
public class IncomeRestService implements IncomesResource {

  private final AuthenticatedUserProvider authenticatedUser;
  private final IncomeService service;
  private final IncomeMapper mapper;

  @Override
  public CompletionStage<Response> saveIncome(String authorization, String callerName, String traceParent,
      IncomeSaveRequest request) {
    return service.save(authenticatedUser.userId(), mapper.from(request))
        .map(id -> Response.created(URI.create("/incomes/" + id)).entity(mapper.toResponse(id)).build())
        .subscribeAsCompletionStage();
  }

  @Override
  public CompletionStage<Void> updateIncome(String authorization, String callerName, String traceParent,
      String incomeId, IncomeUpdateRequest request) {
    return service.update(authenticatedUser.userId(), incomeId, mapper.from(request)).subscribeAsCompletionStage();
  }

  @Override
  public CompletionStage<Void> deleteIncome(String authorization, String callerName, String traceParent,
      String incomeId) {
    return service.delete(authenticatedUser.userId(), incomeId).subscribeAsCompletionStage();
  }
}
