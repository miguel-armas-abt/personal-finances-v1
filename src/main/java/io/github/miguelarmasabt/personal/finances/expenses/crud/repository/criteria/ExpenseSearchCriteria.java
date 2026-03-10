package io.github.miguelarmasabt.personal.finances.expenses.crud.repository.criteria;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
import java.time.Instant;

@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class ExpenseSearchCriteria implements Serializable {

  String ownerId;

  String recipient;


  String currency;

  Instant from;

  Instant to;

  String categoryId;

  boolean includeUndated;

}
