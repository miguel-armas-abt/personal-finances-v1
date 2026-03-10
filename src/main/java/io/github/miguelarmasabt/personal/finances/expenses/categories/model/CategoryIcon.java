package io.github.miguelarmasabt.personal.finances.expenses.categories.model;

import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class CategoryIcon implements Serializable {

  @Pattern(regexp = "^[a-z][a-z0-9_-]{0,31}$")
  private String name;

  @Pattern(regexp = "^(?:RED|ORANGE|YELLOW|GREEN|TEAL|BLUE|PURPLE|PINK)$")
  private String color;
}
