package io.github.miguelarmasabt.personal.finances.commons.movements.dto.params;

import io.github.miguelarmasabt.commons.constants.Regex;
import io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionScope;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.QueryParam;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;

@Setter
@Getter
public class MovementQueryParams implements Serializable {

  @QueryParam("recipient")
  protected String recipient;

  protected String text;

  @QueryParam("categoryId")
  protected String categoryId;

  @QueryParam("currency")
  protected String currency;

  @QueryParam("from")
  @Pattern(regexp = Regex.DATE_ISO_8601)
  protected String from;

  @QueryParam("to")
  @Pattern(regexp = Regex.DATE_ISO_8601)
  protected String to;

  protected boolean includeUndated;

  protected TransactionScope direction;
}