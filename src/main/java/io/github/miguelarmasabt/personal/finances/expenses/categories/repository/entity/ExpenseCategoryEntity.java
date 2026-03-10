package io.github.miguelarmasabt.personal.finances.expenses.categories.repository.entity;

import io.github.miguelarmasabt.personal.finances.expenses.categories.model.CategoryBudgetPeriod;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.CategoryIcon;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.CategoryMatch;
import io.quarkus.mongodb.panache.common.MongoEntity;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.bson.codecs.pojo.annotations.BsonId;
import org.bson.types.ObjectId;

import java.math.BigDecimal;
import java.util.List;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@MongoEntity(collection = "expense_categories")
public class ExpenseCategoryEntity {

  @BsonId
  private ObjectId id;

  private String ownerId;
  private String name;
  private BigDecimal limit;
  private List<RecipientPattern> recipientPatterns;
  private CategoryMatch matching;
  private String currency;
  private CategoryIcon iconStyle;

  private CategoryBudgetPeriod budgetPeriod;

  @Getter
  @Setter
  @AllArgsConstructor
  @NoArgsConstructor
  public static class RecipientPattern {

    private String code;
    private String value;
  }
}
