package io.github.miguelarmasabt.personal.finances.incomes.mapper;

import io.github.miguelarmasabt.commons.utils.DateUtil;
import io.github.miguelarmasabt.personal.finances.incomes.repository.IncomeEntity;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.IncomeSaveRequest;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.IncomeSaveResponse;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.IncomeUpdateRequest;
import io.github.miguelarmasabt.personal.finances.incomes.model.IncomeCadence;
import io.github.miguelarmasabt.personal.finances.incomes.model.IncomeChanges;
import jakarta.enterprise.context.ApplicationScoped;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

@ApplicationScoped
public class IncomeMapper {

  public IncomeChanges from(IncomeSaveRequest request) {
    return new IncomeChanges(instant(request.getDate()), request.getCurrency(),
        new BigDecimal(request.getAmount()), request.getDetail().getSource(), request.getDetail().getComments(),
        request.getIncomeType(), cadence(request.getIncomeCadence()));
  }

  public IncomeChanges from(IncomeUpdateRequest request) {
    return new IncomeChanges(instant(request.getDate()), request.getCurrency(),
        new BigDecimal(request.getAmount()), null, request.getDetail().getComments(),
        request.getIncomeType(), cadence(request.getIncomeCadence()));
  }

  public IncomeEntity toEntity(String ownerId, IncomeChanges income, String currency) {
    IncomeEntity.Detail detail = new IncomeEntity.Detail(
        income.comments(), null, income.source());
    return new IncomeEntity(null, ownerId, null, income.date(), detail, currency,
        income.amount(), income.type(), income.cadence(), null, null);
  }

  public IncomeSaveResponse toResponse(String incomeId) {
    IncomeSaveResponse response = new IncomeSaveResponse();
    response.setIncomeId(incomeId);
    return response;
  }

  private static Instant instant(String date) {
    return Optional.ofNullable(date).map(DateUtil::toInstantAtTime).orElse(null);
  }

  private static IncomeCadence cadence(Enum<?> value) {
    return Optional.ofNullable(value).map(Enum::name).map(IncomeCadence::valueOf).orElse(null);
  }
}
