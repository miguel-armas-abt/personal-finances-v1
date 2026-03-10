package io.github.miguelarmasabt.personal.finances.commons.movements.repository;

import io.github.miguelarmasabt.personal.finances.commons.movements.model.LoanMovement;
import io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionDirection;
import io.smallrye.mutiny.Uni;
import org.bson.types.ObjectId;

import java.math.BigDecimal;
import java.time.Instant;

public interface LoanMovementStore {

  Uni<MovementSnapshot> findByIdForUser(String ownerId, String movementId);

  Uni<MovementSnapshot> insertLoanMovement(MovementSnapshot movement);

  Uni<Long> linkLoanMovement(String ownerId, ObjectId movementId, TransactionDirection direction, String loanId,
      LoanMovement movement, String category, String comments);

  Uni<Void> removeLoanMovements(String ownerId, String loanId, boolean deleteMovements);

  Uni<Long> updateLoanPayment(String ownerId, String loanId, ObjectId movementId, TransactionDirection direction,
      BigDecimal amount, Instant date, String comments);
}
