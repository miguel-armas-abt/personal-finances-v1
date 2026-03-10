package io.github.miguelarmasabt.personal.finances.loans.repository;

import io.quarkus.mongodb.panache.reactive.ReactivePanacheMongoRepository;
import io.quarkus.panache.common.Sort;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import org.bson.types.ObjectId;

import java.util.List;

@ApplicationScoped
public class LoanRepository implements ReactivePanacheMongoRepository<LoanEntity> {

  public Uni<List<LoanEntity>> listByOwner(String ownerId) {
    return list("ownerId", Sort.descending("date", "_id"), ownerId);
  }

  public Uni<LoanEntity> findByOwner(String ownerId, ObjectId id) {
    return find("_id = ?1 and ownerId = ?2", id, ownerId).firstResult();
  }
}
