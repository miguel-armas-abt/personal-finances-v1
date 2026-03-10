package io.github.miguelarmasabt.personal.finances.catalog.currency.repository;

import io.quarkus.mongodb.panache.common.MongoEntity;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.bson.types.ObjectId;
import org.bson.codecs.pojo.annotations.BsonProperty;

import java.time.Instant;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@MongoEntity(collection = "currencies")
public class CurrencyEntity {
  private ObjectId id;
  private String code;
  private String symbol;
  private String name;
  private List<String> aliases;
  private int decimalPrecision;
  private boolean enabled;
  @BsonProperty("default")
  private boolean defaultCurrency;
  private Instant createdAt;
  private Instant updatedAt;
}
