package io.github.miguelarmasabt.personal.finances.commons.receipts.helper;

import io.github.miguelarmasabt.personal.finances.commons.receipts.utils.GmailMessageHeaderUtil;
import io.github.miguelarmasabt.personal.finances.commons.receipts.exceptions.UnsupportedBankReceiptStrategyException;
import io.github.miguelarmasabt.personal.finances.commons.receipts.repository.entity.BankReceiptTemplateEntity;
import io.github.miguelarmasabt.personal.finances.commons.movements.sync.dto.response.ExtractedMovement;
import io.github.miguelarmasabt.commons.repository.google.model.MessageContentResponseWrapper;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;

import java.util.List;
import java.util.function.Function;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;

@ApplicationScoped
@RequiredArgsConstructor
public class BankReceiptMovementExtractorDispatcher {

  private final ExpenseExtractorHelper expenseExtractorHelper;
  private final GenericBankReceiptMovementExtractor genericExtractor;

  public Uni<ExtractedMovement> toDto(MessageContentResponseWrapper message,
      List<BankReceiptTemplateEntity> templates) {
    return forTemplates(templates).apply(message);
  }

  public Function<MessageContentResponseWrapper, Uni<ExtractedMovement>> forTemplates(
      List<BankReceiptTemplateEntity> templates) {
    Uni<List<CurrencyEntity>> catalog = Uni.createFrom().deferred(genericExtractor::loadCurrencies)
        .memoize().indefinitely();
    return message -> toDto(message, templates, catalog);
  }

  private Uni<ExtractedMovement> toDto(MessageContentResponseWrapper message,
      List<BankReceiptTemplateEntity> templates, Uni<List<CurrencyEntity>> catalog) {
    GmailMessageHeaderUtil.GmailMessageHeaders headers =
        GmailMessageHeaderUtil.extractHeaders(message.getPayload());

    BankReceiptTemplateEntity template = expenseExtractorHelper
        .resolveTemplate(templates, headers.from(), headers.subject())
        .orElseThrow(() -> new UnsupportedBankReceiptStrategyException(headers.from(), headers.subject()));

    return genericExtractor.toDto(message, template, catalog);
  }
}