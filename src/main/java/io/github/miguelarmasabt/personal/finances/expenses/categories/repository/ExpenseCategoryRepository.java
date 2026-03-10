package io.github.miguelarmasabt.personal.finances.expenses.categories.repository;

import com.mongodb.client.model.Filters;
import io.github.miguelarmasabt.personal.finances.expenses.categories.exceptions.ExpenseCategoryNotFoundException;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.entity.ExpenseCategoryEntity;
import io.quarkus.mongodb.panache.common.reactive.Panache;
import io.quarkus.mongodb.panache.reactive.ReactivePanacheMongoRepository;
import io.quarkus.panache.common.Sort;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import org.bson.conversions.Bson;
import org.bson.types.ObjectId;

import java.util.List;

@ApplicationScoped
public class ExpenseCategoryRepository implements ReactivePanacheMongoRepository<ExpenseCategoryEntity> {

  public Uni<List<ExpenseCategoryEntity>> findAllForOwner(String ownerId) {
    return list("ownerId", Sort.by("_id"), ownerId);
  }

  public Uni<CategoryCatalog> findCatalog(String ownerId) {
    return findAllForOwner(ownerId).map(CategoryCatalog::new);
  }

  public Uni<ExpenseCategoryEntity> findForOwner(String ownerId, ObjectId categoryId) {
    return find(ownerAndId(ownerId, categoryId)).firstResult()
        .onItem().ifNull().failWith(() -> new ExpenseCategoryNotFoundException(categoryId.toHexString()));
  }

  public Uni<Boolean> nameExistsForOwner(String ownerId, String name) {
    return count("ownerId = ?1 and name = ?2", ownerId, name).map(count -> count > 0);
  }

  public Uni<ExpenseCategoryEntity> updateForOwner(ExpenseCategoryEntity category) {
    Bson filter = ownerAndId(category.getOwnerId(), category.getId());
    return mongoCollection().replaceOne(Panache.getCurrentSession(), filter, category)
        .flatMap(result -> result.getMatchedCount() == 0
            ? Uni.createFrom().failure(new ExpenseCategoryNotFoundException(category.getId().toHexString()))
            : Uni.createFrom().item(category));
  }

  public Uni<Void> deleteForOwner(String ownerId, ObjectId categoryId) {
    return delete(ownerAndId(ownerId, categoryId))
        .flatMap(count -> count == 0
            ? Uni.createFrom().failure(new ExpenseCategoryNotFoundException(categoryId.toHexString()))
            : Uni.createFrom().voidItem());
  }

  private Bson ownerAndId(String ownerId, ObjectId categoryId) {
    return Filters.and(Filters.eq("ownerId", ownerId), Filters.eq("_id", categoryId));
  }
}
