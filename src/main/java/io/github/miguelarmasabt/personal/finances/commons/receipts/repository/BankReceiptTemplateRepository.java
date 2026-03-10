package io.github.miguelarmasabt.personal.finances.commons.receipts.repository;

import io.github.miguelarmasabt.personal.finances.commons.receipts.repository.entity.BankReceiptTemplateEntity;
import io.quarkus.mongodb.panache.reactive.ReactivePanacheMongoRepositoryBase;
import com.mongodb.client.model.Filters;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import org.bson.BsonType;
import org.bson.types.ObjectId;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

@ApplicationScoped
public class BankReceiptTemplateRepository
    implements ReactivePanacheMongoRepositoryBase<BankReceiptTemplateEntity, ObjectId> {

  public Uni<List<BankReceiptTemplateEntity>> findEnabled() {
    return find("enabled", true).list();
  }

  public Uni<List<BankReceiptTemplateEntity>> findEnabledForBank(String bankCode) {
    return find(Filters.and(Filters.eq("bankCode", bankCode), Filters.eq("enabled", true))).list();
  }

  public Uni<List<String>> findEnabledBankCodes() {
    return mongoCollection().distinct("bankCode", Filters.and(Filters.eq("enabled", true),
        Filters.type("bankCode", BsonType.STRING)), String.class).collect().asList();
  }

  public Uni<List<BankReceiptTemplateEntity>> findByCodes(Collection<String> codes) {
    if (Objects.isNull(codes) || codes.isEmpty()) {
      return Uni.createFrom().item(List.of());
    }

    return find("code in ?1", codes).list();
  }
}
