package io.github.miguelarmasabt.personal.finances.expenses.categories.mapper;

import io.github.miguelarmasabt.config.MappingConfig;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.AssignableExpenseCategories;
import io.github.miguelarmasabt.personal.finances.expenses.categories.utils.CategoryName;
import io.github.miguelarmasabt.personal.finances.expenses.categories.utils.ExpenseCategoryMatcher;
import io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionDirection;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.criteria.MovementSearchCriteria;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseEntity;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseUpdatedResponseDto;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseCategoryResponse;
import io.github.miguelarmasabt.personal.finances.commons.movements.sync.dto.response.ExtractedMovement;
import org.apache.commons.lang3.StringUtils;
import org.mapstruct.Mapper;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Mapper(config = MappingConfig.class)
public interface ExpenseCategoryAssignmentMapper {

  default ExtractedMovement assignCategory(ExtractedMovement expense,
                                                   AssignableExpenseCategories categories) {
    return Optional.ofNullable(expense)
        .filter(candidate -> candidate.getDirection() != TransactionDirection.INCOME)
        .filter(candidate -> Objects.nonNull(candidate.getDetail()))
        .map(ExtractedMovement::getDetail)
        .flatMap(detail -> ExpenseCategoryMatcher.resolveCategoryIdentity(detail.getRecipient(), expense.getAmount(),
            expense.getCurrency(), expense.getDate(), categories)
            .map(category -> {
              detail.setCategory(CategoryName.normalize(category.getName()));
              detail.setCategoryId(Objects.toString(category.getId(), null));
              return expense;
            }))
        .orElse(expense);
  }

  default Optional<ExpenseEntity> assignCategory(ExpenseEntity expense,
                                                 AssignableExpenseCategories categories,
                                                 boolean overwriteExistingCategories) {

    return Optional.ofNullable(expense)
        .filter(candidate -> Objects.isNull(candidate.getLoanId()))
        .map(ExpenseEntity::getDetail)
        .flatMap(detail -> ExpenseCategoryMatcher.resolveCategoryIdentity(detail.getRecipient(), expense.getAmount(),
            expense.getCurrency(), expense.getDate(), categories)
            .filter(category -> applyCategory(detail, category, overwriteExistingCategories)))
        .map(category -> expense);
  }

  private boolean applyCategory(ExpenseEntity.Detail detail, ExpenseCategoryResponse category,
                                boolean overwriteExisting) {
    String id = Objects.toString(category.getId(), null);
    String name = CategoryName.normalize(category.getName());
    if (overwriteExisting || (Objects.isNull(detail.getCategoryId()) && StringUtils.isBlank(detail.getCategory()))) {
      if (Objects.equals(detail.getCategoryId(), id) && Objects.equals(detail.getCategory(), name)) {
        return false;
      }
      detail.setCategoryId(id);
      detail.setCategory(name);
      return true;
    }
    return false;
  }

  default ExpenseUpdatedResponseDto toUpdatedResponse(List<String> updatedExpenseIds) {
    ExpenseUpdatedResponseDto response = new ExpenseUpdatedResponseDto();
    response.setIds(updatedExpenseIds);
    return response;
  }

  MovementSearchCriteria toSearchCriteria(String ownerId, Instant from);
}
