package io.github.miguelarmasabt.commons.repository.google.impl;

import io.github.miguelarmasabt.commons.properties.GmailRestClientProperties;
import io.github.miguelarmasabt.commons.repository.google.GmailRepositoryAdapter;
import io.github.miguelarmasabt.commons.repository.google.api.GmailRepository;
import io.github.miguelarmasabt.commons.repository.google.exceptions.MissingGmailPageException;
import io.github.miguelarmasabt.commons.repository.google.exceptions.RepeatedGmailPageTokenException;
import io.github.miguelarmasabt.commons.repository.google.model.MessageContentResponseWrapper;
import io.github.miguelarmasabt.commons.repository.google.model.MessageResponseWrapper;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Response;
import lombok.RequiredArgsConstructor;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.resteasy.reactive.RestResponse;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

@ApplicationScoped
@RequiredArgsConstructor
public class GmailRepositoryAdapterImpl implements GmailRepositoryAdapter {

  private final GmailRestClientProperties properties;

  @RestClient
  GmailRepository gmailRepository;

  @Override
  public Multi<MessageResponseWrapper> getMessagePages(String query) {
    return Multi.createFrom().deferred(() -> getPage(query, null, new HashSet<>()));
  }

  private Multi<MessageResponseWrapper> getPage(String query, String pageToken, Set<String> seenTokens) {
    return gmailRepository.getMessages(query, properties.messages().pageSize(), properties.messages().fields(), pageToken)
        .onItem().ifNull().failWith(MissingGmailPageException::new)
        .onItem().transformToMulti(response -> readPage(query, seenTokens, response));
  }

  private Multi<MessageResponseWrapper> readPage(String query, Set<String> seenTokens,
      RestResponse<MessageResponseWrapper> response) {
    if (response.getStatus() == Response.Status.NO_CONTENT.getStatusCode()) {
      return Multi.createFrom().empty();
    }
    MessageResponseWrapper page = response.getEntity();
    if (Objects.isNull(page)) {
      return Multi.createFrom().failure(new MissingGmailPageException());
    }
    String next = page.getNextPageToken();
    if (Objects.isNull(next) || next.isBlank()) {
      return Multi.createFrom().item(page);
    }
    if (!seenTokens.add(next)) {
      return Multi.createFrom().failure(new RepeatedGmailPageTokenException());
    }
    return Multi.createBy().concatenating().streams(Multi.createFrom().item(page),
        Multi.createFrom().deferred(() -> getPage(query, next, seenTokens)));
  }

  @Override
  public Uni<MessageContentResponseWrapper> getMessageContent(String messageId) {
    String format = properties.messageContent().format();
    return gmailRepository.getMessageContent(messageId, format).map(RestResponse::getEntity);
  }
}
