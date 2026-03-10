package io.github.miguelarmasabt.personal.finances.commons.movements.sync.service.impl;

import io.github.miguelarmasabt.commons.repository.google.exceptions.MissingGmailPageException;
import io.github.miguelarmasabt.commons.repository.sync.checkpoint.SyncCheckpointRepository;
import io.github.miguelarmasabt.commons.repository.sync.checkpoint.enums.SyncScope;
import io.github.miguelarmasabt.personal.finances.settings.SyncBankSettingsService;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.GmailMovementStore;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.MovementSnapshot;
import io.github.miguelarmasabt.personal.finances.commons.movements.sync.dto.response.ExtractedMovement;
import io.github.miguelarmasabt.personal.finances.commons.movements.sync.mapper.GmailMovementSyncMapper;
import io.github.miguelarmasabt.personal.finances.commons.receipts.service.BankReceiptExtractionService;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class GmailMovementSyncServiceImplTest {

  @Test
  void givenAFullBatchAndALaterFailure_whenSyncing_thenKeepsTheSavedBatchAndCheckpoint() {
    String owner = "owner";
    ExtractedMovement receipt = new ExtractedMovement();
    MovementSnapshot movement = new MovementSnapshot();
    List<MovementSnapshot> batch = Collections.nCopies(25, movement);
    MissingGmailPageException failure = new MissingGmailPageException();
    BankReceiptExtractionService extraction = mock(BankReceiptExtractionService.class);
    GmailMovementStore movements = mock(GmailMovementStore.class);
    SyncCheckpointRepository checkpoints = mock(SyncCheckpointRepository.class);
    GmailMovementSyncMapper mapper = mock(GmailMovementSyncMapper.class);
    SyncBankSettingsService banks = mock(SyncBankSettingsService.class);
    GmailMovementSyncServiceImpl service = new GmailMovementSyncServiceImpl(movements, extraction, checkpoints, mapper, banks);
    Instant checkpoint = Instant.parse("2026-12-01T00:00:00Z");
    when(banks.find(owner)).thenReturn(Uni.createFrom().item(new SyncBankSettingsService.Selection(List.of(), List.of("BCP"))));
    when(checkpoints.findStart(owner, SyncScope.GMAIL_MOVEMENTS, "BCP")).thenReturn(Uni.createFrom().item(checkpoint));
    when(extraction.getExtractedMovements(owner, "BCP", checkpoint)).thenReturn(Multi.createBy().concatenating().streams(
        Multi.createFrom().iterable(Collections.nCopies(25, receipt)), Multi.createFrom().failure(failure)));
    when(mapper.toMovement(owner, receipt)).thenReturn(movement);
    when(movements.saveNewGmailMovements(owner, batch)).thenReturn(Uni.createFrom().item(List.of("saved")));

    assertThatThrownBy(() -> service.syncMovements(owner).await().atMost(Duration.ofSeconds(5)))
        .isSameAs(failure);
    verify(movements).saveNewGmailMovements(owner, batch);
    verify(checkpoints).findStart(owner, SyncScope.GMAIL_MOVEMENTS, "BCP");
    verifyNoMoreInteractions(checkpoints);
  }

  @Test
  void givenEmptySuccessfulSearch_whenSyncing_thenDoesNotWriteCheckpoint() {
    String owner = "owner";
    String bank = "BCP";
    Instant start = Instant.parse("2026-01-01T00:00:00Z");
    BankReceiptExtractionService extraction = mock(BankReceiptExtractionService.class);
    GmailMovementStore movements = mock(GmailMovementStore.class);
    SyncCheckpointRepository checkpoints = mock(SyncCheckpointRepository.class);
    GmailMovementSyncMapper mapper = mock(GmailMovementSyncMapper.class);
    SyncBankSettingsService banks = mock(SyncBankSettingsService.class);
    GmailMovementSyncServiceImpl service = new GmailMovementSyncServiceImpl(movements, extraction, checkpoints, mapper, banks);
    when(banks.find(owner)).thenReturn(Uni.createFrom().item(new SyncBankSettingsService.Selection(List.of(), List.of(bank))));
    when(checkpoints.findStart(owner, SyncScope.GMAIL_MOVEMENTS, bank)).thenReturn(Uni.createFrom().item(start));
    when(extraction.getExtractedMovements(owner, bank, start)).thenReturn(Multi.createFrom().empty());

    service.syncMovements(owner).await().atMost(Duration.ofSeconds(5));

    verify(checkpoints).findStart(owner, SyncScope.GMAIL_MOVEMENTS, bank);
    verifyNoMoreInteractions(checkpoints);
    verify(mapper).toResponse(List.of());
    verifyNoInteractions(movements);
  }

  @Test
  void givenNoSelectedBanks_whenSyncing_thenSkipsGmailAndCheckpoints() {
    String owner = "owner";
    BankReceiptExtractionService extraction = mock(BankReceiptExtractionService.class);
    GmailMovementStore movements = mock(GmailMovementStore.class);
    SyncCheckpointRepository checkpoints = mock(SyncCheckpointRepository.class);
    GmailMovementSyncMapper mapper = mock(GmailMovementSyncMapper.class);
    SyncBankSettingsService banks = mock(SyncBankSettingsService.class);
    GmailMovementSyncServiceImpl service = new GmailMovementSyncServiceImpl(movements, extraction, checkpoints, mapper, banks);
    when(banks.find(owner)).thenReturn(Uni.createFrom().item(new SyncBankSettingsService.Selection(List.of(), List.of())));

    service.syncMovements(owner).await().atMost(Duration.ofSeconds(5));

    verify(mapper).toResponse(List.of());
    verifyNoInteractions(extraction, movements, checkpoints);
  }
}
