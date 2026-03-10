package io.github.miguelarmasabt.personal.finances.settings;

import io.github.miguelarmasabt.commons.repository.user.UserRepository;
import io.github.miguelarmasabt.commons.repository.user.entity.UserEntity;
import io.github.miguelarmasabt.personal.finances.catalog.bank.repository.BankEntity;
import io.github.miguelarmasabt.personal.finances.catalog.bank.repository.BankRepository;
import io.github.miguelarmasabt.personal.finances.commons.receipts.repository.BankReceiptTemplateRepository;
import io.github.miguelarmasabt.personal.finances.settings.exceptions.InvalidUserPreferenceException;
import io.github.miguelarmasabt.personal.finances.settings.exceptions.BankReceiptCatalogUnavailableException;
import io.github.miguelarmasabt.personal.finances.settings.exceptions.PreferencesAccountNotFoundException;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@ApplicationScoped
@RequiredArgsConstructor
public class SyncBankSettingsService {

  private final UserRepository users;
  private final BankRepository banks;
  private final BankReceiptTemplateRepository templates;

  public Uni<Selection> find(String userId) {
    return users.findByGoogleSub(userId)
        .map(user -> user.orElseThrow(PreferencesAccountNotFoundException::new))
        .flatMap(user -> availableBanks().map(available -> selection(available, user)));
  }

  public Uni<Selection> update(String userId, Set<String> selectedBankCodes) {
    if (Objects.isNull(selectedBankCodes)) {
      return Uni.createFrom().failure(new InvalidUserPreferenceException("selectedBankCodes"));
    }
    return availableBanks().flatMap(available -> {
      Set<String> availableCodes = available.stream().map(BankEntity::getCode).collect(Collectors.toUnmodifiableSet());
      if (!availableCodes.containsAll(selectedBankCodes)) {
        return Uni.createFrom().failure(new InvalidUserPreferenceException("selectedBankCodes"));
      }
      return users.updateSyncBanks(userId, selectedBankCodes)
          .map(user -> user.orElseThrow(PreferencesAccountNotFoundException::new))
          .map(user -> selection(available, user));
    });
  }

  private Uni<List<BankEntity>> availableBanks() {
    return Uni.combine().all().unis(banks.findCatalog(), templates.findEnabledBankCodes()).with((catalog, bankCodes) -> {
      if (catalog.isEmpty() || (!bankCodes.isEmpty()
          && catalog.stream().noneMatch(bank -> bankCodes.contains(bank.getCode())))) {
        throw new BankReceiptCatalogUnavailableException();
      }
      return catalog.stream()
          .filter(BankEntity::isEnabled)
          .filter(bank -> bankCodes.contains(bank.getCode()))
          .toList();
    });
  }

  private static Selection selection(List<BankEntity> available, UserEntity user) {
    Set<String> configured = user.getSyncBankCodes();
    List<String> codes = available.stream().map(BankEntity::getCode)
        .filter(code -> Objects.nonNull(configured) && configured.contains(code)).toList();
    return new Selection(available, codes);
  }

  public record Selection(List<BankEntity> banks, List<String> selectedBankCodes) {
  }
}
