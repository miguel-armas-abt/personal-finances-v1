package io.github.miguelarmasabt.personal.finances.commons.movements.sync.service.impl;

import io.github.miguelarmasabt.commons.repository.sync.checkpoint.SyncCheckpointRepository;
import io.github.miguelarmasabt.commons.repository.sync.checkpoint.enums.SyncScope;
import io.github.miguelarmasabt.personal.finances.commons.receipts.service.BankReceiptExtractionService;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.GmailMovementStore;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.MovementSnapshot;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementSyncResponseDto;
import io.github.miguelarmasabt.personal.finances.commons.movements.sync.dto.response.ExtractedMovement;
import io.github.miguelarmasabt.personal.finances.commons.movements.sync.mapper.GmailMovementSyncMapper;
import io.github.miguelarmasabt.personal.finances.commons.movements.sync.service.GmailMovementSyncService;
import io.github.miguelarmasabt.personal.finances.settings.SyncBankSettingsService;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import org.jboss.logging.Logger;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Objects;

@RequiredArgsConstructor
@ApplicationScoped
public class GmailMovementSyncServiceImpl implements GmailMovementSyncService {

  private final GmailMovementStore gmailMovements;
  private final BankReceiptExtractionService extractService;
  private final SyncCheckpointRepository syncCheckpointRepository;
  private final GmailMovementSyncMapper syncMapper;
  private final SyncBankSettingsService syncBanks;

  private static final Logger log = Logger.getLogger(GmailMovementSyncServiceImpl.class);
  private static final int WRITE_BATCH_SIZE = 25;

  @Override
  public Uni<MovementSyncResponseDto> syncMovements(String ownerId) {
    return syncBanks.find(ownerId)
        .invoke(selection -> log.infof("Gmail sync: selectedBanks=%s", selection.selectedBankCodes()))
        .onItem().transformToMulti(selection -> Multi.createFrom().iterable(selection.selectedBankCodes()))
        .onItem().transformToUniAndConcatenate(bankCode -> syncBank(ownerId, bankCode))
        .collect().asList()
        .map(banks -> syncMapper.toResponse(banks.stream().flatMap(List::stream).toList()));
  }

  private Uni<List<String>> syncBank(String ownerId, String bankCode) {
    return syncCheckpointRepository.findStart(ownerId, SyncScope.GMAIL_MOVEMENTS, bankCode)
        .flatMap(start -> extractService.getExtractedMovements(ownerId, bankCode, start)
            .group().intoLists().of(WRITE_BATCH_SIZE)
            .onItem().transformToUniAndConcatenate(batch -> saveBatch(ownerId, batch))
            .collect().asList()
            .flatMap(batches -> completeBank(ownerId, bankCode, start, batches)));
  }

  private Uni<SavedBatch> saveBatch(String ownerId, List<ExtractedMovement> extracted) {
    List<MovementSnapshot> movements = extracted.stream()
        .map(movement -> syncMapper.toMovement(ownerId, movement))
        .toList();
    Optional<Instant> newest = extracted.stream()
        .map(ExtractedMovement::getGmailMessageReceivedAt)
        .filter(Objects::nonNull)
        .max(Instant::compareTo);
    return gmailMovements.saveNewGmailMovements(ownerId, movements).map(ids -> new SavedBatch(ids, newest));
  }

  private Uni<List<String>> completeBank(String ownerId, String bankCode, Instant start, List<SavedBatch> batches) {
    Optional<Instant> checkpoint = batches.stream().flatMap(batch -> batch.newest().stream()).max(Instant::compareTo);
    List<String> messageIds = batches.stream().flatMap(batch -> batch.messageIds().stream()).toList();
    return checkpoint.map(value -> syncCheckpointRepository.advance(ownerId, SyncScope.GMAIL_MOVEMENTS, bankCode, value))
        .orElseGet(() -> Uni.createFrom().voidItem())
        .invoke(() -> log.infof("Gmail sync complete: bank=%s, from=%s, imported=%d, checkpoint=%s",
            bankCode, start, messageIds.size(), checkpoint.orElse(null)))
        .replaceWith(messageIds);
  }

  private record SavedBatch(List<String> messageIds, Optional<Instant> newest) {
  }
}
