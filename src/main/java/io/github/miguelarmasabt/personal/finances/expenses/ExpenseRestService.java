package io.github.miguelarmasabt.personal.finances.expenses;

import io.github.miguelarmasabt.commons.utils.DateUtil;
import io.github.miguelarmasabt.personal.finances.expenses.crud.service.ExpenseAnalysisService;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseAnalysis;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseBudgetSummary;
import io.github.miguelarmasabt.personal.finances.auth.security.AuthenticatedUserProvider;
import io.github.miguelarmasabt.personal.finances.expenses.categories.service.ExpenseCategoryAssignmentService;
import io.github.miguelarmasabt.personal.finances.expenses.categories.service.ExpenseCategoryService;
import io.github.miguelarmasabt.personal.finances.commons.movements.dto.params.MovementQueryParams;
import io.github.miguelarmasabt.personal.finances.commons.movements.mapper.MovementSearchMapper;
import io.github.miguelarmasabt.personal.finances.expenses.crud.service.ExpenseService;
import io.github.miguelarmasabt.personal.finances.expenses.csv.service.ExportExpenseCsvService;
import io.github.miguelarmasabt.personal.finances.expenses.csv.service.ImportExpenseCsvService;
import io.github.miguelarmasabt.personal.finances.expenses.csv.utils.FileNameGenerator;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.ExpensesResource;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryAssignmentRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryCreate;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryResponse;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryUpdate;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseSaveRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseUpdateRequestDto;
import io.smallrye.mutiny.Uni;
import io.vertx.core.buffer.Buffer;
import io.quarkus.security.Authenticated;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import lombok.RequiredArgsConstructor;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.RestMulti;
import org.jboss.resteasy.reactive.multipart.FileUpload;

import java.net.URI;
import java.util.Objects;
import java.util.List;
import java.util.concurrent.CompletionStage;

@ApplicationScoped
@Authenticated
@RequiredArgsConstructor
public class ExpenseRestService implements ExpensesResource {

  private final ExpenseRestMapper restMapper;
  private final AuthenticatedUserProvider authenticatedUserProvider;

  private final MovementSearchMapper searchMapper;
  private final ExpenseService expenses;
  private final ExpenseAnalysisService analysis;
  private final ExportExpenseCsvService exportExpenseCsvService;
  private final ImportExpenseCsvService importExpenseCsvService;
  private final ExpenseCategoryService categoryService;
  private final ExpenseCategoryAssignmentService assignmentService;

  @Override
  public CompletionStage<ExpenseAnalysis> getExpenseAnalysis(String authorization, String callerName,
      String traceParent, String from, String to) {
    return analysis.getAnalysis(authenticatedUserProvider.userId(), DateUtil.toInstantAtTime(from),
        DateUtil.toInstantAtTime(to)).subscribeAsCompletionStage();
  }

  @Override
  public CompletionStage<ExpenseBudgetSummary> getExpenseBudgetSummary(String authorization, String callerName,
      String traceParent) {
    return categoryService.getBudgetSummary(authenticatedUserProvider.userId()).subscribeAsCompletionStage();
  }

  @Override
  public CompletionStage<Response> saveExpense(
      String authorization,
      String callerName,
      String traceParent,
      ExpenseSaveRequestDto saveRequest) {

    String ownerId = authenticatedUserProvider.userId();
    return expenses.saveExpense(ownerId, restMapper.toDto(saveRequest))
        .map(response -> Response.status(Response.Status.CREATED)
            .entity(response)
            .location(URI.create("/expenses/" + response.getExpenseId()))
            .build())
        .subscribeAsCompletionStage();
  }

  @Override
  public CompletionStage<Void> updateExpense(
      String authorization,
      String callerName,
      String traceParent,
      String expenseId,
      ExpenseUpdateRequestDto updateRequest) {

    String ownerId = authenticatedUserProvider.userId();
    return expenses.updateExpense(ownerId, expenseId, restMapper.toDto(updateRequest))
        .subscribeAsCompletionStage();
  }

  @Override
  public CompletionStage<Void> deleteExpense(
      String authorization,
      String callerName,
      String traceParent,
      String expenseId) {

    String ownerId = authenticatedUserProvider.userId();
    return expenses.deleteExpense(ownerId, expenseId)
        .subscribeAsCompletionStage();
  }

  @Override
  public CompletionStage<Response> assignCategories(
      String authorization,
      String callerName,
      String traceParent,
      ExpenseCategoryAssignmentRequestDto assignmentRequest) {

    String ownerId = authenticatedUserProvider.userId();
    return Uni.createFrom().item(assignmentRequest)
        .map(restMapper::toDto)
        .flatMap(request -> assignmentService.assignCategories(ownerId, request)
            .map(response -> Objects.isNull(response.getIds()) || response.getIds().isEmpty()
                ? Response.noContent().build()
                : Response.ok(response).build()))
        .subscribeAsCompletionStage();
  }

  @Override
  public RestMulti<Buffer> exportCsv(
      String authorization,
      String callerName,
      String traceParent,
      String recipient,
      String categoryId,
      String currency,
      String from,
      String to) {

    String ownerId = authenticatedUserProvider.userId();
    MovementQueryParams params = searchMapper.toQueryParams(recipient, categoryId, currency, from, to);
    return RestMulti.fromMultiData(exportExpenseCsvService.exportCsv(ownerId, params))
        .header("Content-Disposition", "attachment; filename=\"" + FileNameGenerator.generateFileName() + "\"")
        .header("Content-Type", "text/csv; charset=UTF-8")
        .build();
  }

  @POST
  @Path("/csv/import")
  @Consumes(MediaType.MULTIPART_FORM_DATA)
  public Uni<Response> importCsv(@RestForm("file") FileUpload file) {
    return importExpenseCsvService.importCsv(authenticatedUserProvider.userId(), file)
        .replaceWith(Response.status(Response.Status.CREATED).build());
  }

  @Override
  public CompletionStage<List<ExpenseCategoryResponse>> findAllCategories(
      String authorization,
      String callerName,
      String traceParent) {

    return categoryService.findAllCategories(authenticatedUserProvider.userId())
        .subscribeAsCompletionStage();
  }

  @Override
  public CompletionStage<Response> createExpenseCategory(
      String authorization, String callerName, String traceParent, ExpenseCategoryCreate request) {
    return categoryService.createCategory(authenticatedUserProvider.userId(), restMapper.toCategory(request))
        .map(category -> Response.created(URI.create("/expenses/categories/" + category.getId()))
            .entity(category).build())
        .subscribeAsCompletionStage();
  }

  @Override
  public CompletionStage<ExpenseCategoryResponse> getExpenseCategory(
      String authorization, String callerName, String traceParent, String categoryId) {
    return categoryService.getCategory(authenticatedUserProvider.userId(), categoryId).subscribeAsCompletionStage();
  }

  @Override
  public CompletionStage<ExpenseCategoryResponse> updateExpenseCategory(
      String authorization, String callerName, String traceParent, String categoryId, ExpenseCategoryUpdate request) {
    return categoryService.updateCategory(authenticatedUserProvider.userId(), categoryId, restMapper.toCategory(request),
        !Boolean.FALSE.equals(request.getUpdateExistingExpenses())).subscribeAsCompletionStage();
  }

  @Override
  public CompletionStage<Void> deleteExpenseCategory(
      String authorization, String callerName, String traceParent, String categoryId) {
    return categoryService.deleteCategory(authenticatedUserProvider.userId(), categoryId).subscribeAsCompletionStage();
  }

}
