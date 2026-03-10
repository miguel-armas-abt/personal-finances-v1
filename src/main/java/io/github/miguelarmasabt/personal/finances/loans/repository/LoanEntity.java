package io.github.miguelarmasabt.personal.finances.loans.repository;

import io.github.miguelarmasabt.personal.finances.loans.model.LoanTermsDraft;
import io.quarkus.mongodb.panache.common.MongoEntity;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.bson.codecs.pojo.annotations.BsonId;
import org.bson.types.ObjectId;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@MongoEntity(collection = "loans")
public class LoanEntity {

  @BsonId
  private ObjectId id;
  private String ownerId;
  private String direction;
  private String counterparty;
  private String currency;
  private BigDecimal principal;
  private BigDecimal interest;
  private String dueDate;
  private Instant date;
  private String comments;
  private String principalTransactionId;
  private String linkedTransactionId;
  private List<Payment> payments;
  private TermsBeforeUpdate originalTerms;

  public LoanEntity withTerms(LoanTermsDraft terms) {
    if (originalTerms == null) {
      originalTerms = new TermsBeforeUpdate(interest, dueDate);
    }
    interest = terms.interest();
    dueDate = terms.dueDate().toString();
    return this;
  }

  public boolean matchesOriginalTerms(BigDecimal proposedInterest, String proposedDueDate) {
    BigDecimal openingInterest = originalTerms == null ? interest : originalTerms.getInterest();
    String openingDueDate = originalTerms == null ? dueDate : originalTerms.getDueDate();
    return openingInterest.compareTo(proposedInterest) == 0 && openingDueDate.equals(proposedDueDate);
  }

  @Getter
  @Setter
  @AllArgsConstructor
  @NoArgsConstructor
  public static class TermsBeforeUpdate {
    private BigDecimal interest;
    private String dueDate;
  }

  @Getter
  @Setter
  @AllArgsConstructor
  @NoArgsConstructor
  public static class PaymentBeforeUpdate {
    private BigDecimal amount;
    private Instant date;
    private String comments;
  }

  public BigDecimal totalPaid() {
    return payments.stream().map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  public BigDecimal balanceAfter(BigDecimal paid) {
    return principal.add(interest).subtract(paid);
  }

  @Getter
  @Setter
  @AllArgsConstructor
  @NoArgsConstructor
  public static class Payment {
    private String transactionId;
    private String linkedTransactionId;
    private BigDecimal amount;
    private Instant date;
    private String comments;
    private String requestId;
    private boolean bankReceipt;
    private PaymentBeforeUpdate originalPayment;
  }
}
