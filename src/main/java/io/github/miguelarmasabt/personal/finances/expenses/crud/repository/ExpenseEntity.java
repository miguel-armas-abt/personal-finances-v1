package io.github.miguelarmasabt.personal.finances.expenses.crud.repository;

import io.github.miguelarmasabt.personal.finances.commons.movements.model.LoanMovement;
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
@MongoEntity(collection = ExpenseEntity.COLLECTION)
public class ExpenseEntity {

  public static final String COLLECTION = "expenses";

  @BsonId
  private ObjectId id;
  private String ownerId;
  private String gmailMessageId;
  private Instant date;
  private Detail detail;
  private String currency;
  private BigDecimal amount;
  private String loanId;
  private LoanMovement loanMovement;

  @Getter
  @Setter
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
