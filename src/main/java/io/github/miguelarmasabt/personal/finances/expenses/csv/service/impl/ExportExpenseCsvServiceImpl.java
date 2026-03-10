package io.github.miguelarmasabt.personal.finances.expenses.csv.service.impl;

import io.github.miguelarmasabt.commons.properties.ApplicationProperties;
import io.github.miguelarmasabt.personal.finances.commons.movements.dto.params.MovementQueryParams;
import io.github.miguelarmasabt.personal.finances.commons.movements.service.MovementQueries;
import io.github.miguelarmasabt.personal.finances.expenses.csv.helper.ExportExpenseCsvEncoder;
import io.github.miguelarmasabt.personal.finances.expenses.csv.mapper.ExportExpenseCsvMapper;
import io.github.miguelarmasabt.personal.finances.expenses.csv.service.ExportExpenseCsvService;
import io.smallrye.mutiny.Multi;
import io.vertx.core.buffer.Buffer;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@ApplicationScoped
public class ExportExpenseCsvServiceImpl implements ExportExpenseCsvService {

  private final MovementQueries expenseService;
  private final ExportExpenseCsvMapper csvMapper;
  private final ExportExpenseCsvEncoder csvEncoder;
  private final ApplicationProperties properties;

  @Override
  public Multi<Buffer> exportCsv(String ownerId, MovementQueryParams searchQueryParams) {
    Multi<Buffer> header = Multi.createFrom().item(csvEncoder.encodeHeader());

    Multi<Buffer> body = expenseService.searchMovements(ownerId, searchQueryParams)
        .onItem().transform(csvMapper::toCsvRow)
        .group().intoLists().of(properties.technical().csv().exports().rowsPerChunk())
        .onItem().transform(csvEncoder::encodeRows);

    return Multi.createBy().concatenating().streams(header, body);
  }
}