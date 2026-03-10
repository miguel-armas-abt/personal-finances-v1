package io.github.miguelarmasabt.personal.finances.expenses.categories.repository;

import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.entity.ExpenseCategoryEntity;
import io.github.miguelarmasabt.personal.finances.expenses.categories.utils.CategoryName;
import org.apache.commons.lang3.StringUtils;
import org.bson.types.ObjectId;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class CategoryCatalog {

  private final Map<String, ExpenseCategoryEntity> byId;
  private final Map<String, ExpenseCategoryEntity> byName;

  public CategoryCatalog(List<ExpenseCategoryEntity> categories) {
    byId = categories.stream()
        .collect(Collectors.toUnmodifiableMap(category -> category.getId().toHexString(), Function.identity()));
    byName = categories.stream()
        .collect(Collectors.toUnmodifiableMap(ExpenseCategoryEntity::getName, Function.identity()));
  }

  public Optional<ExpenseCategoryEntity> byId(String id) {
    return id != null && ObjectId.isValid(id) ? Optional.ofNullable(byId.get(new ObjectId(id).toHexString()))
        : Optional.empty();
  }

  public Optional<ExpenseCategoryEntity> byName(String name) {
    return Optional.ofNullable(CategoryName.normalize(name)).filter(StringUtils::isNotBlank).map(byName::get);
  }
}
