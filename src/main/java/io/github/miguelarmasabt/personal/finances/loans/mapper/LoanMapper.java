package io.github.miguelarmasabt.personal.finances.loans.mapper;

import io.github.miguelarmasabt.personal.finances.commons.movements.model.LoanMovement;
import io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionDirection;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.MovementSnapshot;
import io.github.miguelarmasabt.personal.finances.loans.exceptions.InvalidLoanException;
import io.github.miguelarmasabt.personal.finances.loans.model.LoanDraft;
import io.github.miguelarmasabt.personal.finances.loans.model.LoanPaymentDraft;
import io.github.miguelarmasabt.personal.finances.loans.model.LoanSide;
import io.github.miguelarmasabt.personal.finances.loans.repository.LoanEntity;
import io.github.miguelarmasabt.personal.finances.loans.repository.LoanEntity.Payment;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.LoanCreate;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.LoanDirection;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.LoanPaymentCreate;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.LoanPaymentUpdate;
import io.github.miguelarmasabt.personal.finances.loans.model.LoanPaymentChanges;
import io.github.miguelarmasabt.personal.finances.loans.repository.LoanEntity.PaymentBeforeUpdate;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.LoanPaymentResponse;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.LoanResponse;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.LoanStatus;
import io.github.miguelarmasabt.personal.finances.loans.model.LoanTermsDraft;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.LoanUpdate;
import jakarta.enterprise.context.ApplicationScoped;
import org.bson.types.ObjectId;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

@ApplicationScoped
public class LoanMapper {

  private static final Pattern DECIMAL_AMOUNT = Pattern.compile("[0-9]{1,18}(?:[.][0-9]{1,8})?");

  public LoanDraft toDraft(LoanCreate request) {
    LoanSide side = Objects.isNull(request.getDirection()) ? null : LoanSide.valueOf(request.getDirection().name());
    BigDecimal interest = Objects.isNull(request.getInterest()) ? BigDecimal.ZERO : amount(request.getInterest(), true);
    return new LoanDraft(side, optionalText(request.getCounterparty()), request.getCurrency(),
        amount(request.getPrincipal(), false), interest, dueDate(request.getDueDate()), date(request.getDate()),
        submittedComment(request.getComments()), normalizeId(request.getTransactionId()), optionalText(request.getRequestId()));
  }

  public LoanPaymentDraft toDraft(LoanPaymentCreate request) {
    return new LoanPaymentDraft(amount(request.getAmount(), false), date(request.getDate()),
        submittedComment(request.getComments()), normalizeId(request.getTransactionId()), optionalText(request.getRequestId()));
  }

  public LoanPaymentChanges toDraft(LoanPaymentUpdate request) {
    return new LoanPaymentChanges(Objects.isNull(request.getAmount()) ? null : amount(request.getAmount(), false),
        date(request.getDate()), submittedComment(request.getComments()));
  }

  public LoanTermsDraft toDraft(LoanUpdate request) {
    String due = dueDate(request.getDueDate());
    if (Objects.isNull(due)) {
      throw new InvalidLoanException();
    }
    return new LoanTermsDraft(LocalDate.parse(due), amount(request.getInterest(), true));
  }

  public LoanEntity toEntity(ObjectId id, String ownerId, LoanDraft draft, MovementSnapshot movement) {
    return new LoanEntity(id, ownerId, draft.side().name(), draft.counterparty(), draft.currency(), draft.principal(),
        draft.interest(), draft.dueDate(), movement.getDate(), comment(draft.comments(), movement), movement.getId().toHexString(),
        draft.transactionId(), List.of(), null);
  }

  public MovementSnapshot toMovement(String ownerId, String loanId, LoanMovement movement, TransactionDirection direction,
      String currency, BigDecimal amount, Instant date, String comments, String category) {
    MovementSnapshot.Detail detail = new MovementSnapshot.Detail(category, null, optionalText(comments), null, LoanMovement.SOURCE_CODE);
    MovementSnapshot document = new MovementSnapshot(new ObjectId(), ownerId, null, date, detail, currency, amount);
    document.setDirection(direction);
    document.setLoanId(loanId);
    document.setLoanMovement(movement);
    return document;
  }

  public LoanEntity withPayment(LoanEntity loan, LoanPaymentDraft draft, MovementSnapshot movement) {
    List<Payment> payments = new ArrayList<>(loan.getPayments());
    payments.add(new Payment(movement.getId().toHexString(), draft.transactionId(), draft.amount(), movement.getDate(),
        comment(draft.comments(), movement), draft.requestId(), Objects.nonNull(movement.getGmailMessageId()), null));
    loan.setPayments(payments);
    return loan;
  }

  public LoanPaymentChanges resolvePaymentChanges(Payment payment, LoanPaymentChanges changes) {
    return new LoanPaymentChanges(Objects.requireNonNullElse(changes.amount(), payment.getAmount()),
        Objects.requireNonNullElse(changes.date(), payment.getDate()),
        Objects.isNull(changes.comments()) ? payment.getComments() : optionalText(changes.comments()));
  }

  public LoanEntity withUpdatedPayment(LoanEntity loan, Payment payment, LoanPaymentChanges changes,
      boolean bankReceipt) {
    PaymentBeforeUpdate original = Objects.requireNonNullElseGet(payment.getOriginalPayment(),
        () -> new PaymentBeforeUpdate(payment.getAmount(), payment.getDate(), payment.getComments()));
    Payment updated = new Payment(payment.getTransactionId(), payment.getLinkedTransactionId(), changes.amount(),
        changes.date(), changes.comments(), payment.getRequestId(), bankReceipt, original);
    loan.setPayments(loan.getPayments().stream().map(item -> item == payment ? updated : item).toList());
    return loan;
  }

  public LoanResponse toResponse(LoanEntity loan, LocalDate today) {
    BigDecimal paid = loan.totalPaid();
    BigDecimal remaining = loan.balanceAfter(paid);
    LoanResponse response = new LoanResponse();
    response.setId(loan.getId().toHexString());
    response.setDirection(LoanDirection.valueOf(loan.getDirection()));
    response.setCounterparty(loan.getCounterparty());
    response.setCurrency(loan.getCurrency());
    response.setPrincipal(loan.getPrincipal().toPlainString());
    response.setInterest(loan.getInterest().toPlainString());
    response.setDueDate(loan.getDueDate());
    response.setDate(loan.getDate().toString());
    response.setComments(loan.getComments());
    response.setPrincipalTransactionId(loan.getPrincipalTransactionId());
    response.setPaid(paid.toPlainString());
    response.setRemaining(remaining.toPlainString());
    response.setStatus(remaining.signum() == 0 ? LoanStatus.PAID : LoanStatus.OPEN);
    response.setOverdue(remaining.signum() > 0 && LocalDate.parse(loan.getDueDate()).isBefore(today));
    response.setPayments(loan.getPayments().stream()
        .sorted(Comparator.comparing(Payment::getDate).thenComparing(Payment::getTransactionId))
        .map(this::toPaymentResponse).toList());
    return response;
  }

  private LoanPaymentResponse toPaymentResponse(Payment payment) {
    LoanPaymentResponse response = new LoanPaymentResponse();
    response.setTransactionId(payment.getTransactionId());
    response.setAmount(payment.getAmount().toPlainString());
    response.setDate(payment.getDate().toString());
    response.setComments(payment.getComments());
    response.setAmountAndDateEditable(!payment.isBankReceipt());
    return response;
  }

  private static String normalizeId(String value) {
    if (Objects.isNull(value)) {
      return null;
    }
    if (!ObjectId.isValid(value)) {
      throw new InvalidLoanException();
    }
    return new ObjectId(value).toHexString();
  }

  private static String comment(String submitted, MovementSnapshot movement) {
    if (Objects.isNull(submitted) && Objects.nonNull(movement.getDetail())) {
      return optionalText(movement.getDetail().getComments());
    }
    return optionalText(submitted);
  }

  private static String submittedComment(String value) {
    return Objects.isNull(value) ? null : value.strip();
  }

  private static String optionalText(String value) {
    return Objects.isNull(value) || value.isBlank() ? null : value.trim();
  }

  private static String dueDate(String value) {
    try {
      return Objects.isNull(value) ? null : LocalDate.parse(value).toString();
    } catch (DateTimeParseException exception) {
      throw new InvalidLoanException();
    }
  }

  private static Instant date(String value) {
    try {
      return Objects.isNull(value) ? null : OffsetDateTime.parse(value).toInstant().truncatedTo(ChronoUnit.MILLIS);
    } catch (DateTimeParseException exception) {
      throw new InvalidLoanException();
    }
  }

  private static BigDecimal amount(String value, boolean allowZero) {
    if (Objects.isNull(value) || !DECIMAL_AMOUNT.matcher(value).matches()) {
      throw new InvalidLoanException();
    }
    BigDecimal amount = new BigDecimal(value);
    if (!allowZero && amount.signum() == 0) {
      throw new InvalidLoanException();
    }
    return amount;
  }
}
