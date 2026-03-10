package io.github.miguelarmasabt.personal.finances.settings;

import io.github.miguelarmasabt.commons.properties.ApplicationProperties;
import io.github.miguelarmasabt.commons.properties.business.expenses.ExpenseProperties;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.PersonalResource;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategorySettings;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseSettings;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseSyncSettings;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.PersonalFinancesSettings;
import io.quarkus.security.Authenticated;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

@ApplicationScoped
@Authenticated
@RequiredArgsConstructor
public class PersonalFinancesSettingsRestService implements PersonalResource {

  private final ApplicationProperties properties;

  @Override
  public CompletionStage<PersonalFinancesSettings> getPersonalFinancesSettings(
      String authorization, String callerName, String traceParent) {
    ExpenseProperties config = properties.business().expenses();

    ExpenseCategorySettings categories = new ExpenseCategorySettings();
    categories.setAssignmentLookbackDays(config.categories().assignmentLookbackDays());

    ExpenseSyncSettings sync = new ExpenseSyncSettings();
    sync.setInitialCheckpointLookbackDays(config.sync().initialCheckpointLookbackDays());

    ExpenseSettings expenses = new ExpenseSettings();
    expenses.setCategories(categories);
    expenses.setSync(sync);

    PersonalFinancesSettings settings = new PersonalFinancesSettings();
    settings.setExpenses(expenses);
    return CompletableFuture.completedFuture(settings);
  }
}
