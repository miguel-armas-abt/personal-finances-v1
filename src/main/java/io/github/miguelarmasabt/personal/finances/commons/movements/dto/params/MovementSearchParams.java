package io.github.miguelarmasabt.personal.finances.commons.movements.dto.params;

import jakarta.ws.rs.QueryParam;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;

@Setter
@Getter
public class MovementSearchParams extends MovementQueryParams implements Serializable {

  @QueryParam("encodedCursor")
  String encodedCursor;
}