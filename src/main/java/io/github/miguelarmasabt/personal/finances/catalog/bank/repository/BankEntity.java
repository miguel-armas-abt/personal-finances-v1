package io.github.miguelarmasabt.personal.finances.catalog.bank.repository;

import io.quarkus.mongodb.panache.common.MongoEntity;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.bson.codecs.pojo.annotations.BsonId;

@Getter
@Setter
@NoArgsConstructor
@MongoEntity(collection = "banks")
public class BankEntity {

  @BsonId
  private String code;
  private String name;
  private boolean enabled;
}
