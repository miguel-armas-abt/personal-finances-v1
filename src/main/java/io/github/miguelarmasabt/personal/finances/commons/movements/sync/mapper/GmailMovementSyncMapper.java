package io.github.miguelarmasabt.personal.finances.commons.movements.sync.mapper;

import io.github.miguelarmasabt.config.MappingConfig;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementSyncResponseDto;
import org.mapstruct.Mapper;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.MovementSnapshot;
import io.github.miguelarmasabt.personal.finances.commons.movements.sync.dto.response.ExtractedMovement;

import java.util.List;

@Mapper(config = MappingConfig.class)
public interface GmailMovementSyncMapper {

  MovementSnapshot toMovement(String ownerId, ExtractedMovement extracted);

  default MovementSyncResponseDto toResponse(List<String> gmailMessageIds) {
    MovementSyncResponseDto response = new MovementSyncResponseDto();
    response.setGmailMessageIds(gmailMessageIds);
    return response;
  }
}
