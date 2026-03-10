package io.github.miguelarmasabt.commons.repository.google.impl;

import io.github.miguelarmasabt.commons.properties.GmailRestClientProperties;
import io.github.miguelarmasabt.commons.repository.google.api.GmailRepository;
import io.github.miguelarmasabt.commons.repository.google.exceptions.MissingGmailPageException;
import io.github.miguelarmasabt.commons.repository.google.exceptions.RepeatedGmailPageTokenException;
import io.github.miguelarmasabt.commons.repository.google.model.MessageResponseWrapper;
import io.github.miguelarmasabt.commons.repository.google.model.MessageSummary;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.ServiceUnavailableException;
import org.junit.jupiter.api.Test;
import org.jboss.resteasy.reactive.RestResponse;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GmailRepositoryAdapterImplTest {

  private static final String QUERY = "after:1798156800";
  private static final String FIELDS = "messages/id,nextPageToken";
  private static final Duration TIMEOUT = Duration.ofSeconds(5);
  private final GmailRepositoryAdapterImpl adapter = adapter();

  @Test
  void givenContinuationTokens_whenListing_thenIncludesTheFinalPage() {
    MessageResponseWrapper first = page("first", "next");
    MessageResponseWrapper empty = page(null, "final");
    MessageResponseWrapper last = page("last", null);
    when(adapter.gmailRepository.getMessages(QUERY, 200L, FIELDS, null)).thenReturn(Uni.createFrom().item(RestResponse.ok(first)));
    when(adapter.gmailRepository.getMessages(QUERY, 200L, FIELDS, "next")).thenReturn(Uni.createFrom().item(RestResponse.ok(empty)));
    when(adapter.gmailRepository.getMessages(QUERY, 200L, FIELDS, "final")).thenReturn(Uni.createFrom().item(RestResponse.ok(last)));

    assertThat(adapter.getMessagePages(QUERY).collect().asList().await().atMost(TIMEOUT))
        .containsExactly(first, empty, last);
  }

  @Test
  void givenFailedContinuation_whenListing_thenPropagatesFailure() {
    ServiceUnavailableException failure = new ServiceUnavailableException();
    when(adapter.gmailRepository.getMessages(QUERY, 200L, FIELDS, null))
        .thenReturn(Uni.createFrom().item(RestResponse.ok(page("first", "next"))));
    when(adapter.gmailRepository.getMessages(QUERY, 200L, FIELDS, "next"))
        .thenReturn(Uni.createFrom().failure(failure));

    assertThatThrownBy(() -> adapter.getMessagePages(QUERY).collect().asList().await().atMost(TIMEOUT))
        .isSameAs(failure);
  }

  @Test
  void givenOkWithoutBody_whenListing_thenReportsMissingPage() {
    when(adapter.gmailRepository.getMessages(QUERY, 200L, FIELDS, null))
        .thenReturn(Uni.createFrom().item(RestResponse.ok()));

    assertThatThrownBy(() -> adapter.getMessagePages(QUERY).collect().asList().await().atMost(TIMEOUT))
        .isInstanceOf(MissingGmailPageException.class);
  }

  @Test
  void givenNoContentOnFirstPage_whenListing_thenCompletesWithNoMessages() {
    when(adapter.gmailRepository.getMessages(QUERY, 200L, FIELDS, null))
        .thenReturn(Uni.createFrom().item(RestResponse.noContent()));

    assertThat(adapter.getMessagePages(QUERY).collect().asList().await().atMost(TIMEOUT)).isEmpty();
  }

  @Test
  void givenNoContentOnContinuation_whenListing_thenPreservesPreviousPage() {
    MessageResponseWrapper first = page("found", "next");
    when(adapter.gmailRepository.getMessages(QUERY, 200L, FIELDS, null))
        .thenReturn(Uni.createFrom().item(RestResponse.ok(first)));
    when(adapter.gmailRepository.getMessages(QUERY, 200L, FIELDS, "next"))
        .thenReturn(Uni.createFrom().item(RestResponse.noContent()));

    assertThat(adapter.getMessagePages(QUERY).collect().asList().await().atMost(TIMEOUT)).containsExactly(first);
  }

  @Test
  void givenRepeatedPageToken_whenListing_thenReportsPaginationCycle() {
    when(adapter.gmailRepository.getMessages(QUERY, 200L, FIELDS, null))
        .thenReturn(Uni.createFrom().item(RestResponse.ok(page("first", "next"))));
    when(adapter.gmailRepository.getMessages(QUERY, 200L, FIELDS, "next"))
        .thenReturn(Uni.createFrom().item(RestResponse.ok(page("second", "next"))));

    assertThatThrownBy(() -> adapter.getMessagePages(QUERY).collect().asList().await().atMost(TIMEOUT))
        .isInstanceOf(RepeatedGmailPageTokenException.class);
  }

  private static GmailRepositoryAdapterImpl adapter() {
    GmailRestClientProperties properties = mock(GmailRestClientProperties.class, RETURNS_DEEP_STUBS);
    when(properties.messages().pageSize()).thenReturn(200L);
    when(properties.messages().fields()).thenReturn(FIELDS);
    GmailRepositoryAdapterImpl adapter = new GmailRepositoryAdapterImpl(properties);
    adapter.gmailRepository = mock(GmailRepository.class);
    return adapter;
  }

  private static MessageResponseWrapper page(String id, String nextToken) {
    MessageResponseWrapper page = new MessageResponseWrapper();
    page.setNextPageToken(nextToken);
    if (id != null) {
      MessageSummary message = new MessageSummary();
      message.setId(id);
      page.setMessages(List.of(message));
    }
    return page;
  }
}
