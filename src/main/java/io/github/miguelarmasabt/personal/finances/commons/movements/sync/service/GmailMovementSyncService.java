package io.github.miguelarmasabt.personal.finances.commons.movements.sync.service;

import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementSyncResponseDto;
import io.smallrye.mutiny.Uni;

public interface GmailMovementSyncService {

  Uni<MovementSyncResponseDto> syncMovements(String ownerId);
}
