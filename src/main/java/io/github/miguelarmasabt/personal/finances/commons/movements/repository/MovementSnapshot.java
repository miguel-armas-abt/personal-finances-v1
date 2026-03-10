package io.github.miguelarmasabt.personal.finances.commons.movements.repository;

import io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionDirection;
import io.github.miguelarmasabt.personal.finances.incomes.model.IncomeCadence;
import io.github.miguelarmasabt.personal.finances.commons.movements.model.LoanMovement;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.bson.types.ObjectId;

import java.math.BigDecimal;
import java.time.Instant;

@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class MovementSnapshot {

  private ObjectId id;

  private String ownerId;
  private String gmailMessageId;
  private Instant date;
  private Detail detail;
  private String currency;
  private BigDecimal amount;
  private TransactionDirection direction;
  private String incomeType;
  private IncomeCadence incomeCadence;
  private String loanId;
  private LoanMovement loanMovement;

  public MovementSnapshot(ObjectId id, String ownerId, String gmailMessageId, Instant date, Detail detail,
      String currency, BigDecimal amount) {
    this(id, ownerId, gmailMessageId, date, detail, currency, amount, null, null, null, null, null);
  }

  @Setter
  @Getter
  @AllArgsConstructor
  @NoArgsConstructor
  public static class Detail {
    private String category;
    private String categoryId;
    private String comments;
    private String recipient;
    private String source;
  }
}
