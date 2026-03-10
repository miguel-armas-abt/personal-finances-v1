package io.github.miguelarmasabt.personal.finances.commons.movements.repository;

import io.smallrye.mutiny.Uni;

import java.util.List;
import java.util.Set;

public interface GmailMovementStore {

  Uni<Set<String>> existsGmailMessages(String ownerId, List<String> gmailMessageIds);

  Uni<List<String>> saveNewGmailMovements(String ownerId, List<MovementSnapshot> movements);
}
