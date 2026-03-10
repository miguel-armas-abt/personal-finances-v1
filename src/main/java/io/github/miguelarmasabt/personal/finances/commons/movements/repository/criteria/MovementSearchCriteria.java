package io.github.miguelarmasabt.personal.finances.commons.movements.repository.criteria;

import io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionScope;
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
public class MovementSearchCriteria implements Serializable {

  String ownerId;

  String recipient;

  String text;

  String currency;

  Instant from;

  Instant to;

  String categoryId;

  boolean includeUndated;

  TransactionScope direction;

}
