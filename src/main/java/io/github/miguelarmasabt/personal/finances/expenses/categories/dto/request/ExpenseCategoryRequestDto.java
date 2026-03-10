package io.github.miguelarmasabt.personal.finances.expenses.categories.dto.request;

import io.github.miguelarmasabt.personal.finances.expenses.categories.enums.CategoryPattern;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.CategoryBudgetPeriod;
import io.github.miguelarmasabt.personal.finances.expenses.categories.model.CategoryMatch;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class ExpenseCategoryRequestDto implements Serializable {

  @NotBlank
  private String name;

  @NotNull
  @Positive
  private BigDecimal limit;

  @Valid
  private List<RecipientPattern> recipientPatterns;

  @Valid
  private CategoryMatch matching;

  private String currency;

  @Pattern(regexp = "^(?:[a-z][a-z0-9_-]{0,31})?$")
  private String icon;

  private CategoryBudgetPeriod budgetPeriod;

  @Getter
  @Setter
  @AllArgsConstructor
  @NoArgsConstructor
  public static class RecipientPattern {

    @NotNull
    private CategoryPattern code;

    @NotBlank
    private String value;
  }
}
