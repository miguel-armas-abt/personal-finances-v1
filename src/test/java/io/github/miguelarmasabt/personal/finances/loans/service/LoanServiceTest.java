package io.github.miguelarmasabt.personal.finances.loans.service;

import com.mongodb.MongoException;
import io.github.miguelarmasabt.personal.finances.loans.exceptions.InvalidLoanException;
import io.github.miguelarmasabt.personal.finances.loans.exceptions.LoanPaymentExceedsBalanceException;
import io.github.miguelarmasabt.personal.finances.loans.exceptions.ClosedLoanTermsException;
import io.github.miguelarmasabt.personal.finances.loans.exceptions.LoanTermsBelowPaidException;
import io.github.miguelarmasabt.personal.finances.loans.model.LoanTermsDraft;
import io.github.miguelarmasabt.personal.finances.loans.model.LoanPaymentChanges;
import io.github.miguelarmasabt.personal.finances.loans.exceptions.LoanReceiptPaymentImmutableException;
import io.github.miguelarmasabt.personal.finances.loans.mapper.LoanMapper;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyRepository;
import io.github.miguelarmasabt.personal.finances.commons.movements.exceptions.MovementNotFoundException;
import io.github.miguelarmasabt.personal.finances.commons.movements.model.LoanMovement;
import io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionDirection;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.LoanMovementStore;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.MovementSnapshot;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.LoanCreate;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.LoanDirection;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.LoanPaymentCreate;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.LoanResponse;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.LoanStatus;
import io.github.miguelarmasabt.personal.finances.loans.repository.LoanEntity;
import io.github.miguelarmasabt.personal.finances.loans.repository.LoanRepository;
import io.quarkus.mongodb.panache.common.reactive.Panache;
import io.smallrye.mutiny.Uni;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class LoanServiceTest {

  private static final String OWNER = "owner";
  private static final String CURRENCY = "PEN";
  private static final ObjectId LOAN_ID = new ObjectId();
  private static final Instant PRINCIPAL_DATE = Instant.parse("2026-12-15T14:00:00Z");
  private static final Instant PAYMENT_DATE = Instant.parse("2026-12-16T14:00:00.123Z");
  private static final String DUE_DATE = "2026-12-31";

  private final LoanRepository loans = mock(LoanRepository.class);
  private final LoanMovementStore expenses = mock(LoanMovementStore.class);
  private final CurrencyRepository currencies = mock(CurrencyRepository.class);
  private final LoanMapper mapper = new LoanMapper();
  private final LoanService service = new LoanService(loans, expenses, currencies, mapper);

  @ParameterizedTest
  @CsvSource(value = {"RECEIVABLE | INCOME", "PAYABLE | EXPENSE"}, delimiter = '|')
  @DisplayName("Given a loan, partial and final payments write cash flow in the correct direction")
  void givenLoan_WhenPaymentsSettleBalance_ThenCashFlowMatchesDirection(LoanDirection direction,
      TransactionDirection expectedDirection) {
    // Arrange
    LoanEntity loan = loan(direction);
    when(loans.findByOwner(OWNER, LOAN_ID)).thenReturn(Uni.createFrom().item(loan));
    when(loans.update(any(LoanEntity.class)))
        .thenAnswer(invocation -> Uni.createFrom().item(invocation.getArgument(0, LoanEntity.class)));
    when(expenses.insertLoanMovement(any(MovementSnapshot.class)))
        .thenAnswer(invocation -> Uni.createFrom().item(invocation.getArgument(0, MovementSnapshot.class)));
    enableCurrency();

    try (MockedStatic<Panache> ignored = transactions()) {
      // Act
      LoanResponse partial = record(payment("25.25", "2026-12-16T09:00:00.123456-05:00", "first"));
      LoanResponse retry = record(payment("25.25", PAYMENT_DATE.toString(), "first"));
      LoanResponse paid = record(payment("79.75", "2026-12-18T14:00:00Z", "second"));

      // Assert
      assertThat(partial.getStatus()).isEqualTo(LoanStatus.OPEN);
      assertThat(partial.getRemaining()).isEqualTo("79.75");
      assertThat(retry.getPayments()).hasSize(1);
      assertThat(retry.getPayments().getFirst().getDate()).isEqualTo(PAYMENT_DATE.toString());
      assertThat(paid.getStatus()).isEqualTo(LoanStatus.PAID);
      assertThat(new BigDecimal(paid.getRemaining())).isZero();
      assertThat(paid.getPaid()).isEqualTo("105.00");
      assertThat(paid.getPayments()).hasSize(2);
      assertThatThrownBy(() -> record(payment("1.00", "2026-12-19T14:00:00Z", "overpayment")))
          .isInstanceOf(LoanPaymentExceedsBalanceException.class);
      ArgumentCaptor<MovementSnapshot> movements = ArgumentCaptor.captor();
      verify(expenses, times(2)).insertLoanMovement(movements.capture());
      assertThat(movements.getAllValues()).allSatisfy(movement -> {
        assertThat(movement.getDirection()).isEqualTo(expectedDirection);
        assertThat(movement.getLoanMovement()).isEqualTo(LoanMovement.PAYMENT);
        assertThat(movement.getLoanId()).isEqualTo(LOAN_ID.toHexString());
      });
      verify(loans, times(2)).update(loan);
    }
  }

  @Test
  @DisplayName("Given a creation request, replay preserves the original movement and local due date")
  void givenCreation_WhenRequestReplays_ThenPreservesMovementAndDueDate() {
    // Arrange
    LoanCreate request = new LoanCreate();
    request.setDirection(LoanDirection.RECEIVABLE);
    request.setCounterparty("Ada");
    request.setCurrency(CURRENCY);
    request.setPrincipal("100");
    request.setDueDate(DUE_DATE);
    request.setDate("2026-12-15T09:00:00.123999-05:00");
    request.setRequestId("principal-attempt");
    when(loans.findByOwner(eq(OWNER), any(ObjectId.class)))
        .thenReturn(Uni.createFrom().nullItem());
    when(loans.persist(any(LoanEntity.class))).thenAnswer(invocation -> {
      LoanEntity saved = invocation.getArgument(0);
      when(loans.findByOwner(OWNER, saved.getId())).thenReturn(Uni.createFrom().item(saved));
      return Uni.createFrom().item(saved);
    });
    when(expenses.insertLoanMovement(any(MovementSnapshot.class)))
        .thenAnswer(invocation -> Uni.createFrom().item(invocation.getArgument(0, MovementSnapshot.class)));
    enableCurrency();

    try (MockedStatic<Panache> ignored = transactions()) {
      // Act
      LoanResponse created = service.create(OWNER, mapper.toDraft(request), ZoneOffset.UTC).map(loan -> mapper.toResponse(loan, LocalDate.parse(DUE_DATE))).await().indefinitely();
      request.setDate("2026-12-15T14:00:00.123Z");
      LoanResponse retry = service.create(OWNER, mapper.toDraft(request), ZoneOffset.UTC).map(loan -> mapper.toResponse(loan, LocalDate.parse(DUE_DATE))).await().indefinitely();

      // Assert
      assertThat(retry.getId()).isEqualTo(created.getId());
      assertThat(retry.getPrincipalTransactionId()).isEqualTo(created.getPrincipalTransactionId());
      assertThat(retry.getDueDate()).isEqualTo(DUE_DATE);
      assertThat(retry.getDate()).isEqualTo("2026-12-15T14:00:00.123Z");
      ArgumentCaptor<MovementSnapshot> movement = ArgumentCaptor.captor();
      verify(expenses).insertLoanMovement(movement.capture());
      assertThat(movement.getValue().getDirection()).isEqualTo(TransactionDirection.EXPENSE);
      assertThat(movement.getValue().getDetail().getCategory()).isEqualTo("PRÉSTAMO");
      verify(loans).persist(any(LoanEntity.class));
    }
  }

  @Test
  @DisplayName("Given a due date that precedes the principal in the account zone, reject loan creation")
  void givenDueDateBeforePrincipalInAccountZone_WhenCreating_ThenRejectLoan() {
    // Arrange
    LoanCreate request = new LoanCreate();
    request.setDirection(LoanDirection.RECEIVABLE);
    request.setCounterparty("Ada");
    request.setCurrency(CURRENCY);
    request.setPrincipal("100");
    request.setDueDate("2026-12-15");
    request.setDate("2026-12-15T23:30:00Z");
    when(loans.findByOwner(eq(OWNER), any(ObjectId.class))).thenReturn(Uni.createFrom().nullItem());
    when(expenses.insertLoanMovement(any(MovementSnapshot.class)))
        .thenAnswer(invocation -> Uni.createFrom().item(invocation.getArgument(0, MovementSnapshot.class)));
    enableCurrency();

    try (MockedStatic<Panache> ignored = transactions()) {
      // Act and assert
      assertThatThrownBy(() -> service.create(OWNER, mapper.toDraft(request), ZoneId.of("Europe/Paris"))
          .await().indefinitely()).isInstanceOf(InvalidLoanException.class);
      verify(loans, times(0)).persist(any(LoanEntity.class));
    }
  }

  @Test
  @DisplayName("Given an unpaid loan, the account's day determines whether it is overdue")
  void givenUnpaidLoan_WhenMappingDueDay_ThenOnlyLaterDaysAreOverdue() {
    // Arrange
    LoanEntity loan = loan(LoanDirection.RECEIVABLE);
    LocalDate due = LocalDate.parse(DUE_DATE);

    // Act and assert
    assertThat(mapper.toResponse(loan, due).getOverdue()).isFalse();
    assertThat(mapper.toResponse(loan, due.plusDays(1)).getOverdue()).isTrue();
  }

  @Test
  @DisplayName("Given an existing transfer, linking a payment is scoped to the signed-in owner")
  void givenExistingTransfer_WhenItBelongsToAnotherOwner_ThenPaymentIsRejected() {
    // Arrange
    String transferId = new ObjectId().toHexString();
    when(loans.findByOwner(OWNER, LOAN_ID)).thenReturn(Uni.createFrom().item(loan(LoanDirection.RECEIVABLE)));
    when(expenses.findByIdForUser(OWNER, transferId))
        .thenReturn(Uni.createFrom().failure(new MovementNotFoundException(transferId)));
    enableCurrency();
    LoanPaymentCreate payment = payment("25.25", null, "link");
    payment.setTransactionId(transferId);

    try (MockedStatic<Panache> ignored = transactions()) {
      // Act / Assert
      assertThatThrownBy(() -> record(payment)).isInstanceOf(MovementNotFoundException.class);
      verify(expenses).findByIdForUser(OWNER, transferId);
      verifyNoMoreInteractions(expenses);
      verify(loans).findByOwner(OWNER, LOAN_ID);
      verifyNoMoreInteractions(loans);
    }
  }

  @Test
  @DisplayName("Given a linked transfer, retrying without a request key preserves a single payment")
  void givenExistingTransfer_WhenPaymentReplays_ThenItIsLinkedOnlyOnce() {
    // Arrange
    ObjectId transferId = new ObjectId();
    LoanEntity loan = loan(LoanDirection.RECEIVABLE);
    MovementSnapshot transfer = new MovementSnapshot(transferId, OWNER, null, PAYMENT_DATE, null, CURRENCY,
        new BigDecimal("25.25"));
    transfer.setDirection(TransactionDirection.INCOME);
    when(loans.findByOwner(OWNER, LOAN_ID)).thenReturn(Uni.createFrom().item(loan));
    when(loans.update(loan)).thenReturn(Uni.createFrom().item(loan));
    when(expenses.findByIdForUser(OWNER, transferId.toHexString())).thenReturn(Uni.createFrom().item(transfer));
    when(expenses.linkLoanMovement(OWNER, transferId, TransactionDirection.INCOME, LOAN_ID.toHexString(), LoanMovement.PAYMENT, null, "Pago parcial"))
        .thenReturn(Uni.createFrom().item(1L));
    enableCurrency();
    LoanPaymentCreate payment = payment("25.25", null, null);
    payment.setComments("Pago parcial");
    payment.setTransactionId(transferId.toHexString());

    try (MockedStatic<Panache> ignored = transactions()) {
      // Act
      record(payment);
      LoanResponse retry = record(payment);

      // Assert
      assertThat(retry.getPayments()).hasSize(1);
      assertThat(retry.getPayments().getFirst().getTransactionId()).isEqualTo(transferId.toHexString());
      assertThat(retry.getPayments().getFirst().getComments()).isEqualTo("Pago parcial");
      verify(expenses).findByIdForUser(OWNER, transferId.toHexString());
      verify(expenses).linkLoanMovement(OWNER, transferId, TransactionDirection.INCOME, LOAN_ID.toHexString(), LoanMovement.PAYMENT, null, "Pago parcial");
      verifyNoMoreInteractions(expenses);
      verify(loans).update(loan);
    }
  }

  @Test
  @DisplayName("Given a transient transaction failure, retry closes the failed session exactly once")
  void givenTransientTransactionFailure_WhenRetried_ThenCloseFailedSessionOnce() {
    // Arrange
    MongoException failure = new MongoException("Write conflict");
    failure.addLabel(MongoException.TRANSIENT_TRANSACTION_ERROR_LABEL);
    AtomicInteger closedSessions = new AtomicInteger();
    Uni<LoanEntity> aborted = Uni.createFrom().<LoanEntity>failure(failure)
        .eventually(closedSessions::incrementAndGet);

    try (MockedStatic<Panache> transaction = mockStatic(Panache.class)) {
      transaction.when(() -> Panache.withTransaction(org.mockito.Mockito.<Supplier<Uni<LoanEntity>>>any()))
          .thenReturn(aborted, Uni.createFrom().item(loan(LoanDirection.RECEIVABLE)));

      // Act
      LoanResponse result = record(payment("50.00", PAYMENT_DATE.toString(), "retry"));

      // Assert
      assertThat(result.getStatus()).isEqualTo(LoanStatus.OPEN);
      assertThat(closedSessions).hasValue(1);
      transaction.verify(() -> Panache.withTransaction(org.mockito.Mockito.<Supplier<Uni<LoanEntity>>>any()),
          times(2));
    }
  }

  @Test
  @DisplayName("Given a partially paid loan, updating its terms preserves the principal and payments")
  void givenPartiallyPaidLoan_WhenUpdatingTerms_ThenRecalculatesBalanceAndPreservesPayments() {
    // Arrange
    LoanEntity loan = loan(LoanDirection.RECEIVABLE);
    LoanEntity.Payment payment = new LoanEntity.Payment("payment", null, new BigDecimal("30"), PAYMENT_DATE, null, null, false, null);
    loan.setPayments(List.of(payment));
    when(loans.findByOwner(OWNER, LOAN_ID)).thenReturn(Uni.createFrom().item(loan));
    when(loans.update(loan)).thenReturn(Uni.createFrom().item(loan));
    enableCurrency();
    LoanTermsDraft terms = new LoanTermsDraft(LocalDate.parse("2027-01-15"), new BigDecimal("25.50"));

    try (MockedStatic<Panache> ignored = transactions()) {
      // Act
      LoanEntity updated = service.updateTerms(OWNER, LOAN_ID.toHexString(), terms, java.time.ZoneOffset.UTC)
          .await().indefinitely();

      // Assert
      assertThat(updated.getDueDate()).isEqualTo("2027-01-15");
      assertThat(updated.getPrincipal()).isEqualByComparingTo("100");
      assertThat(updated.balanceAfter(updated.totalPaid())).isEqualByComparingTo("95.50");
      assertThat(updated.getPayments()).containsExactly(payment);
      verifyNoInteractions(expenses);
    }
  }

  @Test
  @DisplayName("Given paid installments, editing rejects closed loans and totals below what was paid")
  void givenPaidInstallments_WhenUpdatingTerms_ThenRejectsInconsistentAmounts() {
    // Arrange
    LoanEntity loan = loan(LoanDirection.RECEIVABLE);
    when(loans.findByOwner(OWNER, LOAN_ID)).thenReturn(Uni.createFrom().item(loan));
    LoanTermsDraft terms = new LoanTermsDraft(LocalDate.parse("2027-01-15"), new BigDecimal("3"));

    try (MockedStatic<Panache> ignored = transactions()) {
      loan.setPayments(List.of(new LoanEntity.Payment("payment", null, new BigDecimal("104"), PAYMENT_DATE, null, null, false, null)));

      // Act and assert
      assertThatThrownBy(() -> service.updateTerms(OWNER, LOAN_ID.toHexString(), terms, java.time.ZoneOffset.UTC)
          .await().indefinitely()).isInstanceOf(LoanTermsBelowPaidException.class);
      loan.setPayments(List.of(new LoanEntity.Payment("payment", null, new BigDecimal("105"), PAYMENT_DATE, null, null, false, null)));
      assertThatThrownBy(() -> service.updateTerms(OWNER, LOAN_ID.toHexString(), terms, java.time.ZoneOffset.UTC)
          .await().indefinitely()).isInstanceOf(ClosedLoanTermsException.class);
      verify(loans, times(2)).findByOwner(OWNER, LOAN_ID);
      verifyNoMoreInteractions(loans);
      verifyNoInteractions(expenses);
    }
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  @DisplayName("Payment edits respect bank receipts and recalculate the loan balance")
  void givenExistingPayment_WhenEditing_ThenApplyBankReceiptRules(boolean bankReceipt) {
    // Arrange
    ObjectId paymentId = new ObjectId();
    LoanEntity loan = loan(LoanDirection.RECEIVABLE);
    BigDecimal initial = new BigDecimal("30");
    LoanEntity.Payment payment = new LoanEntity.Payment(paymentId.toHexString(), null, initial, PAYMENT_DATE,
        null, "payment-request", bankReceipt, null);
    loan.setPayments(List.of(payment));
    MovementSnapshot movement = new MovementSnapshot(paymentId, OWNER, bankReceipt ? "receipt" : null,
        PAYMENT_DATE, null, CURRENCY, initial, TransactionDirection.INCOME, null, null, LOAN_ID.toHexString(),
        LoanMovement.PAYMENT);
    when(loans.findByOwner(OWNER, LOAN_ID)).thenReturn(Uni.createFrom().item(loan));
    when(loans.update(loan)).thenReturn(Uni.createFrom().item(loan));
    when(expenses.findByIdForUser(OWNER, paymentId.toHexString())).thenReturn(Uni.createFrom().item(movement));
    BigDecimal revisedAmount = bankReceipt ? initial : new BigDecimal("45");
    when(expenses.updateLoanPayment(OWNER, LOAN_ID.toHexString(), paymentId, TransactionDirection.INCOME,
        revisedAmount, PAYMENT_DATE, "note")).thenReturn(Uni.createFrom().item(1L));
    enableCurrency();

    try (MockedStatic<Panache> ignored = transactions()) {
      // Act and assert
      if (bankReceipt) {
        assertThatThrownBy(() -> service.updatePayment(OWNER, LOAN_ID.toHexString(), paymentId.toHexString(),
            new LoanPaymentChanges(new BigDecimal("31"), null, null)).await().indefinitely())
            .isInstanceOf(LoanReceiptPaymentImmutableException.class);
      }
      LoanEntity updated = service.updatePayment(OWNER, LOAN_ID.toHexString(), paymentId.toHexString(),
          new LoanPaymentChanges(revisedAmount, null, "note")).await().indefinitely();
      assertThat(updated.totalPaid()).isEqualByComparingTo(revisedAmount);
      assertThat(updated.getPayments().getFirst().getComments()).isEqualTo("note");
      assertThat(updated.getPayments().getFirst().getOriginalPayment().getAmount()).isEqualByComparingTo(initial);
      assertThat(record(payment("30", PAYMENT_DATE.toString(), "payment-request")).getPayments()).hasSize(1);
      assertThatThrownBy(() -> service.updatePayment(OWNER, LOAN_ID.toHexString(), paymentId.toHexString(),
          new LoanPaymentChanges(new BigDecimal("106"), null, null)).await().indefinitely())
          .isInstanceOf(LoanPaymentExceedsBalanceException.class);
      verify(expenses).updateLoanPayment(OWNER, LOAN_ID.toHexString(), paymentId, TransactionDirection.INCOME,
          revisedAmount, PAYMENT_DATE, "note");
    }
  }

  private void enableCurrency() {
    CurrencyEntity currency = new CurrencyEntity();
    currency.setCode(CURRENCY);
    currency.setDecimalPrecision(2);
    when(currencies.findEnabledByCode(CURRENCY)).thenReturn(Uni.createFrom().item(currency));
  }

  private static LoanEntity loan(LoanDirection direction) {
    return new LoanEntity(LOAN_ID, OWNER, direction.name(), "Ada", CURRENCY, new BigDecimal("100"),
        new BigDecimal("5"), DUE_DATE, PRINCIPAL_DATE, null, new ObjectId().toHexString(), null, List.of(), null);
  }

  private static LoanPaymentCreate payment(String amount, String date, String requestId) {
    LoanPaymentCreate payment = new LoanPaymentCreate();
    payment.setAmount(amount);
    payment.setDate(date);
    payment.setRequestId(requestId);
    return payment;
  }

  private LoanResponse record(LoanPaymentCreate payment) {
    return service.recordPayment(OWNER, LOAN_ID.toHexString(), mapper.toDraft(payment)).map(loan -> mapper.toResponse(loan, LocalDate.parse(DUE_DATE))).await().indefinitely();
  }

  private static MockedStatic<Panache> transactions() {
    MockedStatic<Panache> transaction = mockStatic(Panache.class);
    transaction.when(() -> Panache.withTransaction(org.mockito.Mockito.<Supplier<Uni<LoanEntity>>>any()))
        .thenAnswer(invocation -> invocation.<Supplier<Uni<LoanEntity>>>getArgument(0).get());
    return transaction;
  }
}
