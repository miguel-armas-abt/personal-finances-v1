package io.github.miguelarmasabt.personal.finances.commons.receipts.service.impl;

import io.github.miguelarmasabt.commons.repository.google.GmailRepositoryAdapter;
import io.github.miguelarmasabt.commons.repository.google.model.MessageContentResponseWrapper;
import io.github.miguelarmasabt.commons.repository.google.model.MessageResponseWrapper;
import io.github.miguelarmasabt.commons.repository.google.model.MessageSummary;
import io.github.miguelarmasabt.personal.finances.commons.receipts.helper.BankReceiptMovementExtractorDispatcher;
import io.github.miguelarmasabt.personal.finances.commons.receipts.helper.GmailQueryBuilder;
import io.github.miguelarmasabt.personal.finances.commons.receipts.repository.BankReceiptTemplateRepository;
import io.github.miguelarmasabt.personal.finances.commons.receipts.repository.entity.BankReceiptTemplateEntity;
import io.github.miguelarmasabt.personal.finances.commons.receipts.service.BankReceiptExtractionService;
import io.github.miguelarmasabt.personal.finances.expenses.categories.mapper.ExpenseCategoryAssignmentMapper;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.AssignableExpenseCategories;
import io.github.miguelarmasabt.personal.finances.expenses.categories.service.ExpenseCategoryService;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.GmailMovementStore;
import io.github.miguelarmasabt.personal.finances.commons.movements.sync.dto.response.ExtractedMovement;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import org.jboss.logging.Logger;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

@ApplicationScoped
@RequiredArgsConstructor
public class BankReceiptExtractionServiceImpl implements BankReceiptExtractionService {

  private static final Logger log = Logger.getLogger(BankReceiptExtractionServiceImpl.class);
  private static final int MESSAGE_CONTENT_CONCURRENCY = 10;

  private final BankReceiptTemplateRepository templateRepository;
  private final GmailQueryBuilder gmailQueryBuilder;
  private final BankReceiptMovementExtractorDispatcher expenseExtractor;
  private final GmailRepositoryAdapter gmailRepository;
  private final ExpenseCategoryService categoryService;
  private final GmailMovementStore gmailMovements;
  private final ExpenseCategoryAssignmentMapper categoryAssignmentMapper;

  @Override
  public Multi<ExtractedMovement> getExtractedMovements(String ownerId, String bankCode, Instant checkpoint) {
    return templateRepository.findEnabledForBank(bankCode)
        .onItem().transformToMulti(templates -> extractExpenses(ownerId, bankCode, checkpoint, templates));
  }

  private Multi<ExtractedMovement> extractExpenses(String ownerId, String bankCode,
                                                           Instant lastCheckpointAt,
                                                           List<BankReceiptTemplateEntity> templates) {
    String query = gmailQueryBuilder.buildBankReceiptQuerySince(templates, lastCheckpointAt);
    if (query.isBlank()) {
      log.warnf("Gmail search skipped: bank=%s, no receipt search criteria among %d enabled templates",
          bankCode, templates.size());
      return Multi.createFrom().empty();
    }

    Function<MessageContentResponseWrapper, Uni<ExtractedMovement>> extract = expenseExtractor.forTemplates(templates);
    return categoryService.findAllAssignableCategories(ownerId)
        .onItem().transformToMulti(categories ->
            gmailRepository.getMessagePages(query)
                .onItem().transform(response -> Optional.ofNullable(response)
                    .map(MessageResponseWrapper::getMessages)
                    .orElse(List.of()))
                .onItem().transformToUniAndConcatenate(messages -> filterNotPersistedMessages(ownerId, messages)
                    .invoke(pending -> log.infof("Gmail search page: bank=%s, matched=%d, pending=%d",
                        bankCode, messages.size(), pending.size())))
                .onItem().transformToMultiAndConcatenate(Multi.createFrom()::iterable)
                .onItem().transformToMulti(message ->
                    this.extractExpenseFromMessage(message, categories, extract).toMulti())
                .merge(MESSAGE_CONTENT_CONCURRENCY)
                .select().where(Objects::nonNull)
                .select().where(expense -> expense.getGmailMessageReceivedAt().isAfter(lastCheckpointAt)));
  }

  private Uni<List<MessageSummary>> filterNotPersistedMessages(String ownerId,
                                                               List<MessageSummary> messages) {
    List<MessageSummary> validMessages = Optional.ofNullable(messages)
        .orElse(List.of())
        .stream()
        .filter(Objects::nonNull)
        .filter(message -> Objects.nonNull(message.getId()))
        .toList();

    List<String> gmailMessageIds = validMessages.stream()
        .map(MessageSummary::getId)
        .distinct()
        .toList();

    if (gmailMessageIds.isEmpty()) {
      return Uni.createFrom().item(List.of());
    }

    return gmailMovements.existsGmailMessages(ownerId, gmailMessageIds)
        .map(existingGmailMessageIds -> {
          Set<String> existingIds = Optional.ofNullable(existingGmailMessageIds)
              .orElse(Set.of());

          return validMessages.stream()
              .filter(message -> !existingIds.contains(message.getId()))
              .toList();
        });
  }

  private Uni<ExtractedMovement> extractExpenseFromMessage(MessageSummary message,
                                                                   AssignableExpenseCategories categories,
                                                                   Function<MessageContentResponseWrapper, Uni<ExtractedMovement>> extract) {
    return gmailRepository.getMessageContent(message.getId())
        .flatMap(messageContent -> extract.apply(messageContent))
        .map(expense -> categoryAssignmentMapper.assignCategory(expense, categories));
  }
}
