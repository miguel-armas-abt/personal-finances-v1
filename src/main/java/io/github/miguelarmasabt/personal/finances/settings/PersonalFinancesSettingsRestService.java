package io.github.miguelarmasabt.personal.finances.settings;

import io.github.miguelarmasabt.commons.properties.ApplicationProperties;
import io.github.miguelarmasabt.commons.properties.business.expenses.ExpenseProperties;
import io.github.miguelarmasabt.personal.finances.auth.security.AuthenticatedUserProvider;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.PersonalResource;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategorySettings;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseSettings;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseSyncSettings;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.PersonalFinancesSettings;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.UserPreferences;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.UserPreferencesUpdate;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.SyncBankSelection;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.SyncBankSettings;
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
  private final AuthenticatedUserProvider authenticatedUser;
  private final UserPreferencesService preferences;
  private final SyncBankSettingsService syncBanks;
  private final SyncBankSettingsMapper syncBankMapper;

  @Override
  public CompletionStage<SyncBankSettings> getSyncBanks(String authorization, String callerName, String traceParent) {
    return syncBanks.find(authenticatedUser.userId()).map(syncBankMapper::toResponse).subscribeAsCompletionStage();
  }

  @Override
  public CompletionStage<SyncBankSettings> updateSyncBanks(String authorization, String callerName, String traceParent,
      SyncBankSelection selection) {
    return syncBanks.update(authenticatedUser.userId(), selection.getSelectedBankCodes()).map(syncBankMapper::toResponse)
        .subscribeAsCompletionStage();
  }

  @Override
  public CompletionStage<UserPreferences> getUserPreferences(String authorization, String callerName,
      String traceParent) {
    return preferences.find(authenticatedUser.userId()).map(this::toResponse).subscribeAsCompletionStage();
  }

  @Override
  public CompletionStage<UserPreferences> updateUserPreferences(String authorization, String callerName,
      String traceParent, UserPreferencesUpdate request) {
    return preferences.update(authenticatedUser.userId(), request.getTimeZone(), request.getCurrency(),
        request.getLanguage()).map(this::toResponse).subscribeAsCompletionStage();
  }

  private UserPreferences toResponse(UserPreferencesService.Preferences preferences) {
    UserPreferences response = new UserPreferences();
    response.setTimeZone(preferences.timeZone().getId());
    response.setCurrency(preferences.currency());
    response.setLanguage(preferences.language());
    return response;
  }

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
