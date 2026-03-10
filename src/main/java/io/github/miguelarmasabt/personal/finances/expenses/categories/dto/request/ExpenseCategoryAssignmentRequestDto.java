package io.github.miguelarmasabt.personal.finances.expenses.categories.dto.request;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;

@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class ExpenseCategoryAssignmentRequestDto implements Serializable {

  private boolean overwriteExistingCategories;
}
