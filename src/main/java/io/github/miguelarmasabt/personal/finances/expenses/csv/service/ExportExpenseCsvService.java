package io.github.miguelarmasabt.personal.finances.expenses.csv.service;

import io.github.miguelarmasabt.personal.finances.commons.movements.dto.params.MovementQueryParams;
import io.smallrye.mutiny.Multi;
import io.vertx.core.buffer.Buffer;

public interface ExportExpenseCsvService {

  Multi<Buffer> exportCsv(String ownerId, MovementQueryParams searchQueryParams);
}
