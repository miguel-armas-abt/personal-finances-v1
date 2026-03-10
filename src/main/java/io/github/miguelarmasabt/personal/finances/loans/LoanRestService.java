package io.github.miguelarmasabt.personal.finances.loans;

import io.github.miguelarmasabt.personal.finances.settings.UserPreferencesService;
import io.smallrye.mutiny.Uni;
import io.github.miguelarmasabt.personal.finances.loans.repository.LoanEntity;
import io.github.miguelarmasabt.personal.finances.auth.security.AuthenticatedUserProvider;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.LoansResource;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.LoanCreate;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.LoanPaymentCreate;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.LoanPaymentUpdate;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.LoanUpdate;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.LoanResponse;
import io.github.miguelarmasabt.personal.finances.loans.mapper.LoanMapper;
import io.github.miguelarmasabt.personal.finances.loans.service.LoanService;
import io.quarkus.security.Authenticated;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletionStage;

@Authenticated
@ApplicationScoped
@RequiredArgsConstructor
public class LoanRestService implements LoansResource {

  private final AuthenticatedUserProvider users;
  private final LoanService loans;
  private final LoanMapper mapper;
  private final UserPreferencesService preferences;

  @Override
  public CompletionStage<List<LoanResponse>> listLoans(String authorization, String callerName, String traceParent) {
    String ownerId = users.userId();
    return preferences.timeZone(ownerId).flatMap(zone -> {
      LocalDate today = LocalDate.now(zone);
      return loans.list(ownerId).map(items -> items.stream().map(loan -> mapper.toResponse(loan, today)).toList());
    }).subscribeAsCompletionStage();
  }

  @Override
  public CompletionStage<LoanResponse> createLoan(String authorization, String callerName, String traceParent,
      LoanCreate data) {
    String ownerId = users.userId();
    return preferences.timeZone(ownerId)
        .flatMap(zone -> loans.create(ownerId, mapper.toDraft(data), zone)
            .map(loan -> mapper.toResponse(loan, LocalDate.now(zone))))
        .subscribeAsCompletionStage();
  }

  @Override
  public CompletionStage<LoanResponse> getLoan(String authorization, String callerName, String traceParent,
      String loanId) {
    String ownerId = users.userId();
    return response(ownerId, loans.get(ownerId, loanId)).subscribeAsCompletionStage();
  }

  @Override
  public CompletionStage<LoanResponse> recordLoanPayment(String authorization, String callerName, String traceParent,
      String loanId, LoanPaymentCreate data) {
    String ownerId = users.userId();
    return response(ownerId, loans.recordPayment(ownerId, loanId, mapper.toDraft(data))).subscribeAsCompletionStage();
  }

  @Override
  public CompletionStage<LoanResponse> updateLoan(String authorization, String callerName, String traceParent,
      String loanId, LoanUpdate data) {
    String ownerId = users.userId();
    return preferences.timeZone(ownerId)
        .flatMap(zone -> loans.updateTerms(ownerId, loanId, mapper.toDraft(data), zone)
            .map(loan -> mapper.toResponse(loan, LocalDate.now(zone))))
        .subscribeAsCompletionStage();
  }

  @Override
  public CompletionStage<Void> deleteLoan(String authorization, String callerName, String traceParent,
      String loanId, Boolean deleteMovements) {
    return loans.delete(users.userId(), loanId, Boolean.TRUE.equals(deleteMovements)).subscribeAsCompletionStage();
  }

  @Override
  public CompletionStage<LoanResponse> updateLoanPayment(String authorization, String callerName, String traceParent,
      String loanId, String transactionId, LoanPaymentUpdate data) {
    String ownerId = users.userId();
    return response(ownerId, loans.updatePayment(ownerId, loanId, transactionId, mapper.toDraft(data)))
        .subscribeAsCompletionStage();
  }

  private Uni<LoanResponse> response(String ownerId, Uni<LoanEntity> loan) {
    return preferences.timeZone(ownerId)
        .flatMap(zone -> loan.map(item -> mapper.toResponse(item, LocalDate.now(zone))));
  }
}
