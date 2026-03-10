package io.github.miguelarmasabt.personal.finances.catalog.bank.repository;

import io.quarkus.mongodb.panache.reactive.ReactivePanacheMongoRepositoryBase;
import io.quarkus.panache.common.Sort;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

@ApplicationScoped
public class BankRepository implements ReactivePanacheMongoRepositoryBase<BankEntity, String> {

  public Uni<List<BankEntity>> findCatalog() {
    return listAll(Sort.by("name", "_id"));
  }
}
