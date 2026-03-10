package io.github.miguelarmasabt.personal.finances.catalog.currency.repository;

import io.quarkus.mongodb.panache.reactive.ReactivePanacheMongoRepositoryBase;
import io.github.miguelarmasabt.commons.exceptions.CurrencyDefaultNotFoundException;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import org.bson.types.ObjectId;

import java.util.List;

@ApplicationScoped
public class CurrencyRepository implements ReactivePanacheMongoRepositoryBase<CurrencyEntity, ObjectId> {
  public Uni<List<CurrencyEntity>> findEnabled() {
    return find("enabled", true).list();
  }

  public Uni<List<CurrencyEntity>> findEnabledSorted() {
    return findEnabled().map(currencies -> {
      validateDefaultCurrency(currencies);
      return currencies.stream().sorted(java.util.Comparator.comparing(CurrencyEntity::getCode)).toList();
    });
  }

  public Uni<CurrencyEntity> findDefaultEnabled() {
    return findEnabled().map(this::validateDefaultCurrency);
  }

  public Uni<CurrencyEntity> findEnabledByCode(String code) {
    return find("code = ?1 and enabled = ?2", code, true).firstResult();
  }

  public CurrencyEntity defaultCurrencyFrom(List<CurrencyEntity> currencies) {
    List<CurrencyEntity> defaults = currencies.stream().filter(CurrencyEntity::isDefaultCurrency).toList();
    if (defaults.size() != 1) {
      throw new CurrencyDefaultNotFoundException();
    }
    return defaults.getFirst();
  }

  private CurrencyEntity validateDefaultCurrency(List<CurrencyEntity> currencies) {
    return defaultCurrencyFrom(currencies);
  }
}
