package io.github.miguelarmasabt.commons.repository.google;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.miguelarmasabt.commons.repository.google.headers.GmailHeadersFactory;
import io.github.miguelarmasabt.commons.repository.google.model.MessageContentResponseWrapper;
import io.github.miguelarmasabt.commons.repository.google.model.MessageResponseWrapper;
import io.github.miguelarmasabt.commons.repository.google.model.MessageSummary;
import io.github.miguelarmasabt.personal.finances.expenses.bank.receipts.helper.GmailQueryBuilder;
import io.github.miguelarmasabt.personal.finances.expenses.bank.receipts.repository.entity.BankReceiptTemplateEntity;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.MultivaluedMap;
import org.jboss.logging.Logger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
@TestProfile(GmailContentSearchingIT.GmailTestProfile.class)
class GmailContentSearchingIT {

  private static final Logger log = Logger.getLogger(GmailContentSearchingIT.class);

  private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(20);

  @Inject
  GmailRepositoryAdapter repository;

  @Inject
  TestGmailHeadersFactory headersFactory;

  @Inject
  ObjectMapper objectMapper;

  @Inject
  GmailQueryBuilder gmailQueryBuilder;

  @Execution(ExecutionMode.SAME_THREAD)
  @ParameterizedTest(name = "[{index}] {0}")
  @CsvFileSource(
      resources = "/expenses/bank-receipts/gmail-content-searching.csv",
      numLinesToSkip = 1)
  @DisplayName("Given Gmail search parameters, when a message matches, then save the first message as JSON")
  void givenGmailSearchParameters_WhenMessageMatches_ThenSaveFirstMessageAsJson(
      String code,
      String messageSender,
      String messageSubject) throws IOException {

    // Arrange
    String messageAfterDate = "2026/03/08";
    String authorization = "ya29.a0AehfTOlJ0ybuNKK9BYC0ttDRGqOC_4K8-32VmEeF1lLCmleyge0LJz9lBlFcz2Xk_ORYzI0OrBxhcAWyjOjzOOeB8349VkWQIPdnuCwhmBzzK4AoqWMYYOGD9RhU4i0f0aTf71TZAmsge2u69URt2OIA620Irb7nG7wlQIMswcclhmKNNPkPLeIGTqGWgxFtCwavpBlGP6-bxMfmZ-ELZQBp3YJeXNsUf-I9wJv7ftUkX7F2VrpTI3m3XxzeCQL8KpI8z6ZYYEJ6IVUOLoW0kLmgHP4aCgYKAfkSARYSFQHGX2MiXviW1D36GcPj8B-NvgiAfQ0290";

    headersFactory.setAuthorization(authorization);

    BankReceiptTemplateEntity template = new BankReceiptTemplateEntity();
    template.setEnabled(true);
    template.setGmail(new BankReceiptTemplateEntity.Gmail(messageSender, List.of(messageSubject)));

    String query = gmailQueryBuilder.buildBankReceiptQueryAfter(List.of(template), messageAfterDate);

    // Act
    MessageResponseWrapper response = repository.getMessages(query)
        .await().atMost(REQUEST_TIMEOUT);

    List<MessageSummary> messages = Optional.ofNullable(response)
        .map(MessageResponseWrapper::getMessages)
        .orElseGet(List::of);

    if (messages.isEmpty()) {
      log.infof("No Gmail messages found for %s", code);
      return;
    }

    String messageId = messages.getFirst().getId();
    MessageContentResponseWrapper content = repository.getMessageContent(messageId)
        .await().atMost(REQUEST_TIMEOUT);

    // Assert
    assertNotNull(content);
    assertEquals(messageId, content.getId());
    assertTrue(code != null && code.matches("[A-Za-z0-9]+_[A-Za-z0-9_]+"),
        "Expected a receipt code with a bank prefix and an underscore");
    String bank = code.substring(0, code.indexOf('_'));
    Path receipt = Path.of("src/test/resources/expenses/bank-receipts", bank, code + ".json");
    Files.createDirectories(receipt.getParent());
    objectMapper.writerWithDefaultPrettyPrinter().writeValue(receipt.toFile(), content);
  }

  @Alternative
  @ApplicationScoped
  public static class TestGmailHeadersFactory extends GmailHeadersFactory {

    private static final String BEARER_PREFIX = "Bearer ";
    private volatile String accessToken;

    public void setAuthorization(String authorization) {
      accessToken = authorization.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())
          ? authorization.substring(BEARER_PREFIX.length()).strip()
          : authorization;
    }

    @Override
    public MultivaluedMap<String, String> update(MultivaluedMap<String, String> incomingHeaders,
                                                 MultivaluedMap<String, String> clientOutgoingHeaders) {
      MultivaluedMap<String, String> headers = new MultivaluedHashMap<>(incomingHeaders);
      headers.putSingle("gmail-access-token", accessToken);
      return super.update(headers, clientOutgoingHeaders);
    }
  }

  public static class GmailTestProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
      return Map.of(
          "quarkus.mongodb.devservices.enabled", "false",
          "quarkus.rest-client.gmail.url", "https://gmail.googleapis.com/gmail/v1",
          "quarkus.rest-client.gmail.logging.scope", "none",
          "quarkus.rest-client.gmail.params.messages.page-size", "1");
    }

    @Override
    public Set<Class<?>> getEnabledAlternatives() {
      return Set.of(TestGmailHeadersFactory.class);
    }
  }
}
