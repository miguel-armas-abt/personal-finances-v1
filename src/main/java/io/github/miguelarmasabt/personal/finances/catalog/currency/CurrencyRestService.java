package io.github.miguelarmasabt.personal.finances.catalog.currency;

import io.github.miguelarmasabt.personal.finances.catalog.currency.service.CurrencyCatalogService;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.CurrenciesResource;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.CurrencyDto;
import io.quarkus.security.Authenticated;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;

import java.util.concurrent.CompletionStage;
import java.util.List;

@ApplicationScoped
@Authenticated
@RequiredArgsConstructor
public class CurrencyRestService implements CurrenciesResource {
  private final CurrencyCatalogService service;

  @Override
  public CompletionStage<List<CurrencyDto>> listCurrencies(String authorization, String callerName, String traceParent) {
    return service.listCurrencies().subscribeAsCompletionStage();
  }
}
