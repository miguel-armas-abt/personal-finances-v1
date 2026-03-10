package io.github.miguelarmasabt.personal.finances.settings;

import io.github.miguelarmasabt.config.MappingConfig;
import io.github.miguelarmasabt.personal.finances.catalog.bank.repository.BankEntity;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.SyncBank;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.SyncBankSettings;
import org.mapstruct.Mapper;

@Mapper(config = MappingConfig.class)
public interface SyncBankSettingsMapper {

  SyncBankSettings toResponse(SyncBankSettingsService.Selection selection);

  SyncBank toBank(BankEntity bank);
}
