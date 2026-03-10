package io.github.miguelarmasabt.personal.finances.expenses.csv.dto;

import io.github.miguelarmasabt.commons.constants.Regex;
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

@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class ExpenseCsvRowDto implements Serializable {

  private String gmailMessageId;
  @NotBlank
  @Pattern(regexp = Regex.DATE_ISO_8601, message = "{date.pattern}")
  private String date;
  @NotBlank
  private String source;
  private String currency;
  @NotNull
  @Positive
  private BigDecimal amount;
  private String category;
  private String comments;
  private String recipient;
}