package io.github.miguelarmasabt.commons.repository.google;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.miguelarmasabt.commons.repository.google.headers.GmailHeadersFactory;
import io.github.miguelarmasabt.commons.repository.google.model.MessageContentResponseWrapper;
import io.github.miguelarmasabt.commons.repository.google.model.MessageResponseWrapper;
import io.github.miguelarmasabt.commons.repository.google.model.MessageSummary;
import io.github.miguelarmasabt.personal.finances.expenses.bank.receipts.BankReceiptFixtures;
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
import org.junit.jupiter.params.aggregator.ArgumentsAccessor;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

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
  @CsvFileSource(resources = BankReceiptFixtures.CSV_RESOURCE, numLinesToSkip = 1, delimiter = '|')
  @DisplayName("Given Gmail search parameters, when a message matches, then save the first message as JSON")
  void givenGmailSearchParameters_WhenMessageMatches_ThenSaveFirstMessageAsJson(ArgumentsAccessor row)
      throws IOException {

    if (Boolean.FALSE.equals(row.getBoolean(1))) {
      return;
    }

    String code = row.getString(0);
    String messageSender = row.getString(2);
    String messageSubject = row.getString(3);
    Path receipt = Path.of("src/test/resources", BankReceiptFixtures.relativePath(code));

    // Arrange
    String afterDate = "2026/09/01";
    String beforeDate = null;
    String containsText = null;
    String authorization = "<access token>";

    headersFactory.setAuthorization(authorization);

    BankReceiptTemplateEntity template = new BankReceiptTemplateEntity();
    template.setEnabled(true);
    List<String> subjects = Optional.ofNullable(messageSubject).map(List::of).orElse(List.of());
    template.setGmail(new BankReceiptTemplateEntity.Gmail(messageSender, subjects));

    String query = gmailQueryBuilder.buildBankReceiptQuery(List.of(template), afterDate, beforeDate, containsText);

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
    public Set<Class<?>> getEnabledAlternatives() {
      return Set.of(TestGmailHeadersFactory.class);
    }
  }
}
