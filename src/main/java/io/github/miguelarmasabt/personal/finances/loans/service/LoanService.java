package io.github.miguelarmasabt.personal.finances.loans.service;

import com.mongodb.MongoException;
import io.github.miguelarmasabt.personal.finances.loans.exceptions.ClosedLoanTermsException;
import io.github.miguelarmasabt.personal.finances.loans.exceptions.LoanTermsBelowPaidException;
import io.github.miguelarmasabt.personal.finances.loans.model.LoanTermsDraft;
import io.github.miguelarmasabt.personal.finances.loans.exceptions.InvalidLoanException;
import io.github.miguelarmasabt.personal.finances.loans.exceptions.LoanNotFoundException;
import io.github.miguelarmasabt.personal.finances.loans.exceptions.LoanMovementConflictException;
import io.github.miguelarmasabt.personal.finances.loans.exceptions.LoanPaymentExceedsBalanceException;
import io.github.miguelarmasabt.personal.finances.loans.exceptions.LoanPaymentBeforePrincipalException;
import io.github.miguelarmasabt.personal.finances.loans.mapper.LoanMapper;
import io.github.miguelarmasabt.personal.finances.loans.model.LoanDraft;
import io.github.miguelarmasabt.personal.finances.loans.model.LoanPaymentDraft;
import io.github.miguelarmasabt.personal.finances.loans.model.LoanPaymentChanges;
import io.github.miguelarmasabt.personal.finances.loans.exceptions.LoanPaymentNotFoundException;
import io.github.miguelarmasabt.personal.finances.loans.exceptions.LoanReceiptPaymentImmutableException;
import io.github.miguelarmasabt.personal.finances.loans.model.LoanSide;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyRepository;
import io.github.miguelarmasabt.personal.finances.commons.movements.model.LoanMovement;
import io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionDirection;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.LoanMovementStore;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.MovementSnapshot;
import io.github.miguelarmasabt.personal.finances.loans.repository.LoanEntity;
import io.github.miguelarmasabt.personal.finances.loans.repository.LoanEntity.Payment;
import io.github.miguelarmasabt.personal.finances.loans.repository.LoanRepository;
import io.quarkus.mongodb.panache.common.reactive.Panache;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

@ApplicationScoped
@RequiredArgsConstructor
public class LoanService {

  private static final String LOAN_CATEGORY = "PRÉSTAMO";
  private static final int DUPLICATE_KEY = 11000;
  private static final int MAX_TRANSACTION_RETRIES = 3;

  private final LoanRepository loans;
  private final LoanMovementStore movements;
  private final CurrencyRepository currencies;
  private final LoanMapper mapper;

  public Uni<List<LoanEntity>> list(String ownerId) {
    return loans.listByOwner(ownerId);
  }

  public Uni<LoanEntity> get(String ownerId, String loanId) {
    return find(ownerId, loanId);
  }

  public Uni<LoanEntity> create(String ownerId, LoanDraft draft, ZoneId zone) {
    if (Objects.isNull(draft.counterparty()) || draft.counterparty().length() > 100 || Objects.isNull(draft.side())
        || Objects.isNull(draft.dueDate()) || (Objects.isNull(draft.transactionId()) && Objects.isNull(draft.date()))) {
      throw new InvalidLoanException();
    }

    ObjectId id = loanId(ownerId, draft.requestId(), draft.transactionId());
    return inTransaction(() -> loans.findByOwner(ownerId, id).flatMap(existing -> {
      if (Objects.nonNull(existing)) {
        if (!sameLoan(existing, draft)) {
          throw new LoanMovementConflictException();
        }
        return Uni.createFrom().item(existing);
      }
      return currencyPrecision(draft.currency(), draft.principal(), draft.interest()).chain(() ->
          movement(ownerId, id.toHexString(), LoanMovement.PRINCIPAL, draft.side().principalDirection(),
              draft.currency(), draft.principal(), draft.date(), draft.comments(), draft.transactionId()))
          .flatMap(principal -> {
            LocalDate principalDay = principal.getDate().atZone(zone).toLocalDate();
            if (LocalDate.parse(draft.dueDate()).isBefore(principalDay)) {
              throw new InvalidLoanException();
            }
            return loans.persist(mapper.toEntity(id, ownerId, draft, principal));
          });
    }), true, MAX_TRANSACTION_RETRIES);
  }

  public Uni<LoanEntity> updateTerms(String ownerId, String loanId, LoanTermsDraft terms, ZoneId zone) {
    return inTransaction(() -> find(ownerId, loanId).flatMap(loan -> {
      if (loan.getDueDate().equals(terms.dueDate().toString()) && loan.getInterest().compareTo(terms.interest()) == 0) {
        return Uni.createFrom().item(loan);
      }
      BigDecimal paid = loan.totalPaid();
      if (loan.balanceAfter(paid).signum() == 0) {
        throw new ClosedLoanTermsException();
      }
      if (terms.dueDate().isBefore(loan.getDate().atZone(zone).toLocalDate()) || terms.interest().signum() < 0) {
        throw new InvalidLoanException();
      }
      if (loan.getPrincipal().add(terms.interest()).compareTo(paid) < 0) {
        throw new LoanTermsBelowPaidException();
      }
      return currencyPrecision(loan.getCurrency(), terms.interest())
          .chain(() -> loans.update(loan.withTerms(terms)));
    }), false, MAX_TRANSACTION_RETRIES);
  }

  public Uni<LoanEntity> recordPayment(String ownerId, String loanId, LoanPaymentDraft draft) {
    if (Objects.isNull(draft.transactionId()) && Objects.isNull(draft.date())) {
      throw new InvalidLoanException();
    }

    return inTransaction(() -> find(ownerId, loanId).flatMap(loan -> {
      Payment previous = loan.getPayments().stream()
          .filter(payment -> (Objects.nonNull(draft.requestId()) && draft.requestId().equals(payment.getRequestId()))
              || (Objects.nonNull(draft.transactionId()) && draft.transactionId().equals(payment.getTransactionId())))
          .findFirst().orElse(null);
      if (Objects.nonNull(previous)) {
        if (!samePayment(previous, draft)) {
          throw new LoanMovementConflictException();
        }
        return Uni.createFrom().item(loan);
      }
      if (draft.amount().compareTo(loan.balanceAfter(loan.totalPaid())) > 0) {
        throw new LoanPaymentExceedsBalanceException();
      }
      LoanSide side = LoanSide.valueOf(loan.getDirection());
      return currencyPrecision(loan.getCurrency(), draft.amount()).chain(() ->
          movement(ownerId, loan.getId().toHexString(), LoanMovement.PAYMENT, side.paymentDirection(),
              loan.getCurrency(), draft.amount(), draft.date(), draft.comments(), draft.transactionId()))
          .flatMap(payment -> {
            if (payment.getDate().isBefore(loan.getDate())) {
              throw new LoanPaymentBeforePrincipalException();
            }
            return loans.update(mapper.withPayment(loan, draft, payment));
          });
    }), false, MAX_TRANSACTION_RETRIES);
  }

  public Uni<Void> delete(String ownerId, String loanId, boolean deleteMovements) {
    return inTransaction(() -> find(ownerId, loanId).flatMap(loan ->
        movements.removeLoanMovements(ownerId, loan.getId().toHexString(), deleteMovements)
            .chain(() -> loans.delete(loan))), true, MAX_TRANSACTION_RETRIES);
  }

  public Uni<LoanEntity> updatePayment(String ownerId, String loanId, String paymentId, LoanPaymentChanges changes) {
    if (!ObjectId.isValid(paymentId)) {
      throw new LoanPaymentNotFoundException();
    }

    return inTransaction(() -> find(ownerId, loanId).flatMap(loan -> {
      String movementId = new ObjectId(paymentId).toHexString();
      Payment payment = loan.getPayments().stream()
          .filter(item -> movementId.equals(item.getTransactionId()))
          .findFirst().orElseThrow(LoanPaymentNotFoundException::new);
      LoanPaymentChanges revised = mapper.resolvePaymentChanges(payment, changes);
      if (revised.date().isBefore(loan.getDate())) {
        throw new LoanPaymentBeforePrincipalException();
      }
      BigDecimal available = loan.balanceAfter(loan.totalPaid().subtract(payment.getAmount()));
      if (revised.amount().compareTo(available) > 0) {
        throw new LoanPaymentExceedsBalanceException();
      }
      String canonicalLoanId = loan.getId().toHexString();
      return movements.findByIdForUser(ownerId, movementId).flatMap(movement -> {
        boolean bankReceipt = Objects.nonNull(movement.getGmailMessageId());
        if (bankReceipt && (revised.amount().compareTo(movement.getAmount()) != 0
            || !revised.date().equals(movement.getDate()))) {
          throw new LoanReceiptPaymentImmutableException();
        }
        TransactionDirection direction = LoanSide.valueOf(loan.getDirection()).paymentDirection();
        if (direction != movement.getDirection() || !canonicalLoanId.equals(movement.getLoanId())
            || movement.getLoanMovement() != LoanMovement.PAYMENT) {
          throw new LoanMovementConflictException();
        }
        return currencyPrecision(loan.getCurrency(), revised.amount())
            .chain(() -> movements.updateLoanPayment(ownerId, canonicalLoanId, movement.getId(), direction,
                revised.amount(), revised.date(), revised.comments()))
            .flatMap(matched -> {
              if (matched != 1L) {
                throw new LoanMovementConflictException();
              }
              return loans.update(mapper.withUpdatedPayment(loan, payment, revised, bankReceipt));
            });
      });
    }), false, MAX_TRANSACTION_RETRIES);
  }

  private Uni<MovementSnapshot> movement(String ownerId, String loanId, LoanMovement movement,
      TransactionDirection expectedDirection, String currency, BigDecimal amount, Instant date,
      String comments, String transactionId) {
    String category = expectedDirection == TransactionDirection.EXPENSE ? LOAN_CATEGORY : null;
    if (Objects.isNull(transactionId)) {
      return movements.insertLoanMovement(
          mapper.toMovement(ownerId, loanId, movement, expectedDirection, currency, amount, date, comments, category));
    }
    return movements.findByIdForUser(ownerId, transactionId).flatMap(transaction -> {
      TransactionDirection actualDirection = Objects.requireNonNullElse(transaction.getDirection(),
          TransactionDirection.EXPENSE);
      if (actualDirection != expectedDirection || !currency.equals(transaction.getCurrency())
          || amount.compareTo(transaction.getAmount()) != 0 || Objects.isNull(transaction.getDate())
          || Objects.nonNull(transaction.getLoanId())
          || (Objects.nonNull(date) && !date.equals(transaction.getDate()))) {
        throw new LoanMovementConflictException();
      }
      return movements.linkLoanMovement(ownerId, transaction.getId(), expectedDirection, loanId, movement, category, comments).map(modified -> {
        if (modified != 1L) {
          throw new LoanMovementConflictException();
        }
        return transaction;
      });
    });
  }

  private Uni<LoanEntity> find(String ownerId, String loanId) {
    if (!ObjectId.isValid(loanId)) {
      throw new LoanNotFoundException();
    }
    return loans.findByOwner(ownerId, new ObjectId(loanId)).onItem().ifNull()
        .failWith(LoanNotFoundException::new);
  }

  private Uni<Void> currencyPrecision(String code, BigDecimal... amounts) {
    if (Objects.isNull(code)) {
      throw new InvalidLoanException();
    }
    return currencies.findEnabledByCode(code).onItem().invoke(currency -> {
      if (Objects.isNull(currency)) {
        throw new InvalidLoanException();
      }
      for (BigDecimal amount : amounts) {
        if (amount.stripTrailingZeros().scale() > currency.getDecimalPrecision()) {
          throw new InvalidLoanException();
        }
      }
    }).replaceWithVoid();
  }

  private static <T> Uni<T> inTransaction(Supplier<Uni<T>> work, boolean retryDuplicate, int retriesRemaining) {
    return Uni.createFrom().deferred(() -> Panache.withTransaction(work))
        .onFailure(failure -> retriesRemaining > 0 && failure instanceof MongoException mongo
            && (mongo.hasErrorLabel(MongoException.TRANSIENT_TRANSACTION_ERROR_LABEL)
                || (retryDuplicate && mongo.getCode() == DUPLICATE_KEY)))
        .recoverWithUni(failure -> inTransaction(work, retryDuplicate, retriesRemaining - 1));
  }

  private static ObjectId loanId(String ownerId, String requestId, String transactionId) {
    if (Objects.isNull(requestId) && Objects.isNull(transactionId)) {
      return new ObjectId();
    }
    String identity = Objects.nonNull(requestId) ? "request:" + requestId : "transaction:" + transactionId;
    String uuid = UUID.nameUUIDFromBytes((ownerId + ":" + identity).getBytes(StandardCharsets.UTF_8)).toString();
    return new ObjectId(uuid.replace("-", "").substring(0, 24));
  }

  private static boolean sameLoan(LoanEntity loan, LoanDraft draft) {
    return loan.getDirection().equals(draft.side().name()) && loan.getCounterparty().equals(draft.counterparty())
        && loan.getCurrency().equals(draft.currency()) && loan.getPrincipal().compareTo(draft.principal()) == 0
        && loan.matchesOriginalTerms(draft.interest(), draft.dueDate())
        && sameComment(draft.comments(), loan.getComments(), draft.transactionId())
        && Objects.equals(draft.transactionId(), loan.getLinkedTransactionId())
        && (Objects.isNull(draft.date()) || draft.date().equals(loan.getDate()));
  }

  private static boolean sameComment(String requested, String stored, String transactionId) {
    return (Objects.isNull(requested) && Objects.nonNull(transactionId))
        || Objects.equals(Objects.isNull(requested) || requested.isBlank() ? null : requested, stored);
  }

  private static boolean samePayment(Payment payment, LoanPaymentDraft draft) {
    LoanEntity.PaymentBeforeUpdate original = payment.getOriginalPayment();
    BigDecimal amount = Objects.isNull(original) ? payment.getAmount() : original.getAmount();
    Instant date = Objects.isNull(original) ? payment.getDate() : original.getDate();
    String comments = Objects.isNull(original) ? payment.getComments() : original.getComments();
    return amount.compareTo(draft.amount()) == 0 && sameComment(draft.comments(), comments, draft.transactionId())
        && Objects.equals(draft.transactionId(), payment.getLinkedTransactionId())
        && (Objects.isNull(draft.date()) || draft.date().equals(date));
  }
}
