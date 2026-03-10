package io.github.miguelarmasabt.personal.finances.commons.receipts.service;

import io.github.miguelarmasabt.personal.finances.commons.movements.sync.dto.response.ExtractedMovement;
import io.smallrye.mutiny.Multi;

import java.time.Instant;

public interface BankReceiptExtractionService {

  Multi<ExtractedMovement> getExtractedMovements(String ownerId, String bankCode, Instant checkpoint);
}
