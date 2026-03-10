package io.github.miguelarmasabt.personal.finances.expenses.bank.receipts;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mongodb.client.model.UpdateOptions;
import io.github.miguelarmasabt.commons.repository.google.model.MessageContentResponseWrapper;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyRepository;
import io.github.miguelarmasabt.personal.finances.expenses.bank.receipts.helper.BankReceiptExpenseExtractorDispatcher;
import io.github.miguelarmasabt.personal.finances.expenses.bank.receipts.repository.BankReceiptTemplateRepository;
import io.github.miguelarmasabt.personal.finances.expenses.bank.receipts.repository.entity.BankReceiptTemplateEntity;
import io.github.miguelarmasabt.personal.finances.expenses.sync.dto.response.ExtractExpenseResponseDto;
import io.github.miguelarmasabt.tools.JsonSerializer;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.bson.Document;
import org.jboss.logging.Logger;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.aggregator.ArgumentsAccessor;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

@QuarkusTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BankReceiptTemplateExtractionTest {

  private static final Logger log = Logger.getLogger(BankReceiptTemplateExtractionTest.class);

  private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
  private final JsonSerializer jsonSerializer = new JsonSerializer(objectMapper);

  @Inject
  BankReceiptTemplateRepository templateRepository;

  @Inject
  BankReceiptExpenseExtractorDispatcher dispatcher;

  @Inject
  CurrencyRepository currencyRepository;

  @BeforeAll
  void setup() {
    populateCurrencies();
    populateBankReceiptTemplates();
  }

  @ParameterizedTest(name = "[{index}] {0}")
  @CsvFileSource(resources = BankReceiptFixtures.CSV_RESOURCE, numLinesToSkip = 1, delimiter = '|')
  @DisplayName("Given bank receipt templates stored in MongoDB, when extracting Gmail receipt, then return expense DTO")
  void givenBankReceiptTemplatesStoredInMongo_WhenExtractReceipt_ThenReturnExpenseDto(ArgumentsAccessor row)
      throws JsonProcessingException {
    String expectedSource = extractionCode(row);
    MessageContentResponseWrapper message = readMessage(expectedSource);

    List<BankReceiptTemplateEntity> templates = templateRepository.findEnabled()
        .await()
        .indefinitely();

    ExtractExpenseResponseDto result = dispatcher.toDto(message, templates)
        .await()
        .indefinitely();

    if (Objects.nonNull(result)) {
      log.info(objectMapper.writeValueAsString(result));
    }

    assertAll(
        () -> assertNotNull(result),
        () -> assertNotNull(result.getDetail()),
        () -> assertEquals(expectedSource, result.getDetail().getSource()),
        () -> assertNotNull(result.getGmailMessageId()),
        () -> assertNotNull(result.getGmailMessageReceivedAt()),
        () -> assertNotNull(result.getDate()),
        () -> assertNotNull(result.getCurrency()),
        () -> assertTrue(result.getAmount().compareTo(BigDecimal.ZERO) > 0),
        () -> assertNotNull(result.getDetail().getRecipient()),
        () -> assertFalse(result.getDetail().getRecipient().isBlank())
    );
  }

  @ParameterizedTest(name = "[{index}] template exists for {0}")
  @CsvFileSource(resources = BankReceiptFixtures.CSV_RESOURCE, numLinesToSkip = 1, delimiter = '|')
  @DisplayName("Given seed data, when loading templates from MongoDB, then all required templates exist")
  void givenSeedData_WhenLoadingTemplatesFromMongo_ThenTemplateExists(ArgumentsAccessor row) {
    String expectedCode = extractionCode(row);
    List<BankReceiptTemplateEntity> templates = templateRepository.findEnabled()
        .await()
        .indefinitely();

    Set<String> codes = templates.stream()
        .filter(Objects::nonNull)
        .map(BankReceiptTemplateEntity::getCode)
        .collect(Collectors.toSet());

    assertTrue(codes.contains(expectedCode), "Missing template: " + expectedCode);
  }

  private void populateCurrencies() {
    CurrencySeed seed = jsonSerializer.readElementFromFile("/catalog/currency/currencies.seed.json", CurrencySeed.class);
    Date now = new Date();

    for (Document currency : seed.currencies()) {
      Document fields = new Document(currency);
      fields.remove("code");
      fields.append("updatedAt", now);

      currencyRepository.mongoCollection().updateOne(
              new Document("code", currency.getString("code")),
              new Document("$set", fields).append("$setOnInsert", new Document("createdAt", now)),
              new UpdateOptions().upsert(true)
          )
          .await()
          .indefinitely();
    }
  }

  private void populateBankReceiptTemplates() {
    templateRepository.deleteAll()
        .await()
        .indefinitely();

    BankReceiptTemplateSeed seed = jsonSerializer.readElementFromFile(
        "/expenses/bank-receipts/bank-receipt-templates.seed.json",
        BankReceiptTemplateSeed.class
    );

    List<BankReceiptTemplateEntity> templates = BankReceiptTemplateSeedResolver.resolve(seed);

    templateRepository.persist(templates)
        .await()
        .indefinitely();
  }

  private record CurrencySeed(List<Document> currencies) {
  }

  private static String extractionCode(ArgumentsAccessor row) {
    String code = row.getString(0);
    assumeTrue(Boolean.TRUE.equals(row.getBoolean(1)), () -> "Extraction pending for " + code);
    return code;
  }

  private MessageContentResponseWrapper readMessage(String code) {
    return jsonSerializer.readElementFromFile(
        "/" + BankReceiptFixtures.relativePath(code),
        MessageContentResponseWrapper.class
    );
  }
}
