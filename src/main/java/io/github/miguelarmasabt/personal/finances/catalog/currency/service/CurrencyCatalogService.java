package io.github.miguelarmasabt.personal.finances.catalog.currency.service;

import io.github.miguelarmasabt.personal.finances.catalog.currency.mapper.CurrencyMapper;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyRepository;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.CurrencyDto;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;

import java.util.List;

@ApplicationScoped
@RequiredArgsConstructor
public class CurrencyCatalogService {

  private final CurrencyRepository repository;
  private final CurrencyMapper mapper;

  public Uni<List<CurrencyDto>> listCurrencies() {
    return repository.findEnabledSorted().map(mapper::toDto);
  }
}
