package io.github.miguelarmasabt.personal.finances.commons.movements.sync.dto.response;

import io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionDirection;
import io.github.miguelarmasabt.personal.finances.incomes.model.IncomeCadence;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;

@Builder
@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class ExtractedMovement implements Serializable {

  private String gmailMessageId;
  private Instant gmailMessageReceivedAt;
  private Instant date;
  private ReceiptDetail detail;
  private String currency;
  private BigDecimal amount;
  private TransactionDirection direction;
  private String incomeType;
  private IncomeCadence incomeCadence;

  @Builder
  @Setter
  @Getter
  @AllArgsConstructor
  @NoArgsConstructor
  public static class ReceiptDetail {
    private String category;
    private String categoryId;
    private String recipient;
    private String source;
  }
}