package io.github.miguelarmasabt.personal.finances.expenses.categories.mapper;

import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.CategoryCatalog;

import io.github.miguelarmasabt.personal.finances.expenses.categories.exceptions.InvalidCategoryIdentityException;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.entity.ExpenseCategoryEntity;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseEntity.Detail;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Objects;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ExpenseCategoryLinkMapper {

  public static void attachById(Detail detail, CategoryCatalog categories) {
    if (Objects.isNull(detail) || Objects.isNull(detail.getCategoryId())) {
      return;
    }
    ExpenseCategoryEntity category = categories.byId(detail.getCategoryId())
        .orElseThrow(InvalidCategoryIdentityException::new);
    detail.setCategory(category.getName());
    detail.setCategoryId(category.getId().toHexString());
  }

  public static void attachByName(Detail detail, CategoryCatalog categories) {
    if (Objects.nonNull(detail)) {
      categories.byName(detail.getCategory())
          .ifPresent(category -> detail.setCategoryId(category.getId().toHexString()));
    }
  }

  public static void prepareUpdate(Detail requested, Detail existing, CategoryCatalog categories) {
    if (Objects.isNull(requested) || Objects.isNull(requested.getCategoryId())) {
      return;
    }
    String existingId = Objects.isNull(existing) ? null : existing.getCategoryId();
    if (Objects.nonNull(existingId) && existingId.equalsIgnoreCase(requested.getCategoryId())) {
      requested.setCategoryId(null);
      return;
    }
    attachById(requested, categories);
  }
}
