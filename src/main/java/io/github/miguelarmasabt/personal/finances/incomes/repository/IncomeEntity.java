package io.github.miguelarmasabt.personal.finances.incomes.repository;

import io.github.miguelarmasabt.personal.finances.commons.movements.model.LoanMovement;
import io.github.miguelarmasabt.personal.finances.incomes.model.IncomeCadence;
import io.quarkus.mongodb.panache.common.MongoEntity;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.bson.codecs.pojo.annotations.BsonId;
import org.bson.types.ObjectId;

import java.math.BigDecimal;
import java.time.Instant;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@MongoEntity(collection = IncomeEntity.COLLECTION)
public class IncomeEntity {

  public static final String COLLECTION = "incomes";

  @BsonId
  private ObjectId id;
  private String ownerId;
  private String gmailMessageId;
  private Instant date;
  private Detail detail;
  private String currency;
  private BigDecimal amount;
  private String incomeType;
  private IncomeCadence incomeCadence;
  private String loanId;
  private LoanMovement loanMovement;

  @Getter
  @Setter
  @AllArgsConstructor
  @NoArgsConstructor
  public static class Detail {
    private String comments;
    private String recipient;
    private String source;
  }
}
