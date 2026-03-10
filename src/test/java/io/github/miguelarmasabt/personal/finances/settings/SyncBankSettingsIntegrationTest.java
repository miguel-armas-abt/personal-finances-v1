package io.github.miguelarmasabt.personal.finances.settings;

import io.github.miguelarmasabt.commons.repository.google.GmailRepositoryAdapter;
import io.github.miguelarmasabt.commons.repository.google.model.MessageResponseWrapper;
import io.github.miguelarmasabt.commons.repository.sync.checkpoint.SyncCheckpointRepository;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.GmailMovementStore;
import io.github.miguelarmasabt.personal.finances.commons.receipts.helper.BankReceiptMovementExtractorDispatcher;
import io.github.miguelarmasabt.personal.finances.commons.receipts.helper.GmailQueryBuilder;
import io.github.miguelarmasabt.personal.finances.commons.receipts.service.impl.BankReceiptExtractionServiceImpl;
import io.github.miguelarmasabt.personal.finances.expenses.categories.mapper.ExpenseCategoryAssignmentMapper;
import io.github.miguelarmasabt.personal.finances.expenses.categories.service.ExpenseCategoryService;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import io.github.miguelarmasabt.commons.repository.sync.checkpoint.enums.SyncScope;
import io.github.miguelarmasabt.commons.repository.user.UserRepository;
import io.github.miguelarmasabt.commons.repository.user.entity.UserEntity;
import io.github.miguelarmasabt.personal.finances.catalog.bank.repository.BankEntity;
import io.github.miguelarmasabt.personal.finances.catalog.bank.repository.BankRepository;
import io.github.miguelarmasabt.personal.finances.commons.receipts.repository.BankReceiptTemplateRepository;
import io.github.miguelarmasabt.personal.finances.commons.receipts.repository.entity.BankReceiptTemplateEntity;
import io.github.miguelarmasabt.personal.finances.settings.exceptions.InvalidUserPreferenceException;
import io.github.miguelarmasabt.personal.finances.settings.exceptions.BankReceiptCatalogUnavailableException;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@QuarkusTest
class SyncBankSettingsIntegrationTest {

  @Inject
  UserRepository users;

  @Inject
  BankRepository banks;

  @Inject
  BankReceiptTemplateRepository receipts;

  @Inject
  SyncBankSettingsService settings;

  @Inject
  SyncCheckpointRepository checkpoints;

  @Test
  @DisplayName("Only enabled banks with templates are selectable and an empty choice is persisted")
  void givenBanksAndReceiptTemplates_whenUpdatingSelection_thenHonorExplicitEmptyChoice() {
    // Arrange
    String availableCode = "TEST_" + new ObjectId().toHexString();
    String unavailableCode = "TEST_" + new ObjectId().toHexString();
    BankEntity available = bank(availableCode);
    BankEntity unavailable = bank(unavailableCode);
    BankReceiptTemplateEntity receipt = new BankReceiptTemplateEntity();
    receipt.setId(new ObjectId());
    receipt.setBankCode(availableCode);
    receipt.setCode(availableCode + "_TEMPLATE");
    receipt.setEnabled(true);
    receipt.setGmail(new BankReceiptTemplateEntity.Gmail("receipts@example.com", List.of("Abono")));
    BankReceiptTemplateEntity disabled = new BankReceiptTemplateEntity();
    disabled.setId(new ObjectId());
    disabled.setBankCode(availableCode);
    disabled.setCode(availableCode + "_DISABLED");
    disabled.setEnabled(false);
    UserEntity user = new UserEntity();
    user.setId(new ObjectId());
    String ownerId = "google-" + new ObjectId().toHexString();
    user.setGoogleSub(ownerId);

    try {
      receipts.persist(List.of(receipt, disabled)).await().indefinitely();
      users.persist(user).await().indefinitely();
      assertThatThrownBy(() -> settings.find(ownerId).await().indefinitely())
          .isInstanceOf(BankReceiptCatalogUnavailableException.class);

      banks.persist(available).await().indefinitely();
      banks.persist(unavailable).await().indefinitely();

      // Act and assert
      SyncBankSettingsService.Selection initial = settings.find(ownerId).await().indefinitely();
      assertThat(initial.selectedBankCodes()).isEmpty();
      assertThat(initial.banks()).extracting(BankEntity::getCode).contains(availableCode).doesNotContain(unavailableCode);
      assertThat(settings.update(ownerId, Set.of()).await().indefinitely().selectedBankCodes()).isEmpty();
      assertThat(settings.find(ownerId).await().indefinitely().selectedBankCodes()).isEmpty();
      assertThatThrownBy(() -> settings.update(ownerId, Set.of(unavailableCode)).await().indefinitely())
          .isInstanceOf(InvalidUserPreferenceException.class);
      assertThat(settings.update(ownerId, Set.of(availableCode)).await().indefinitely().selectedBankCodes())
          .containsExactly(availableCode);
      assertThat(receipts.findEnabledForBank(availableCode).await().indefinitely())
          .extracting(BankReceiptTemplateEntity::getCode).containsExactly(receipt.getCode());
      assertThat(receipts.findEnabledForBank(unavailableCode).await().indefinitely()).isEmpty();

      GmailRepositoryAdapter gmail = mock(GmailRepositoryAdapter.class);
      ExpenseCategoryService categories = mock(ExpenseCategoryService.class);
      Instant from = Instant.ofEpochSecond(1800000000L);
      String query = "{(from:receipts@example.com subject:\"Abono\")} after:1799999999";
      when(categories.findAllAssignableCategories(ownerId)).thenReturn(Uni.createFrom().nullItem());
      when(gmail.getMessagePages(query)).thenReturn(Multi.createFrom().item(new MessageResponseWrapper()));
      BankReceiptExtractionServiceImpl extraction = new BankReceiptExtractionServiceImpl(receipts,
          new GmailQueryBuilder(), mock(BankReceiptMovementExtractorDispatcher.class), gmail, categories,
          mock(GmailMovementStore.class), mock(ExpenseCategoryAssignmentMapper.class));

      assertThat(extraction.getExtractedMovements(ownerId, availableCode, from).collect().asList().await().indefinitely())
          .isEmpty();
      verify(gmail).getMessagePages(query);
    } finally {
      users.deleteById(user.getId()).await().indefinitely();
      receipts.deleteById(receipt.getId()).await().indefinitely();
      receipts.deleteById(disabled.getId()).await().indefinitely();
      banks.deleteById(availableCode).await().indefinitely();
      banks.deleteById(unavailableCode).await().indefinitely();
    }
  }

  @Test
  @DisplayName("Bank checkpoints advance independently and reject earlier timestamps")
  void givenMultipleBanks_whenAdvancingCheckpoint_thenKeepSeparateMonotonicPositions() {
    // Arrange
    String ownerId = new ObjectId().toHexString();
    Instant latest = Instant.parse("2026-01-10T00:00:00Z");
    Instant earlier = latest.minusSeconds(30);
    SyncScope scope = SyncScope.GMAIL_MOVEMENTS;

    try {
      // Act
      checkpoints.advance(ownerId, scope, "FIRST", latest).await().indefinitely();
      checkpoints.advance(ownerId, scope, "SECOND", earlier).await().indefinitely();
      checkpoints.advance(ownerId, scope, "FIRST", earlier).await().indefinitely();

      // Assert
      assertThat(checkpoints.findStart(ownerId, scope, "FIRST").await().indefinitely()).isEqualTo(latest);
      assertThat(checkpoints.findStart(ownerId, scope, "SECOND").await().indefinitely()).isEqualTo(earlier);
      assertThat(checkpoints.count("ownerId", ownerId).await().indefinitely()).isEqualTo(2);
    } finally {
      checkpoints.delete("ownerId", ownerId).await().indefinitely();
    }
  }

  private static BankEntity bank(String code) {
    BankEntity bank = new BankEntity();
    bank.setCode(code);
    bank.setName(code);
    bank.setEnabled(true);
    return bank;
  }
}
