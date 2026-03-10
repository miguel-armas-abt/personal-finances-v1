package io.github.miguelarmasabt.personal.finances.commons.movements.mapper;

import io.github.miguelarmasabt.personal.finances.commons.movements.model.LoanMovement;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.MovementSnapshot;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MovementSearchMapperTest {

  @Test
  void givenAnExistingLoanMovementWithNoSource_whenMapping_thenReturnsALoanSource() {
    MovementSnapshot movement = new MovementSnapshot(new ObjectId(), "owner", null, Instant.EPOCH,
        new MovementSnapshot.Detail(null, null, null, null, null), "PEN", BigDecimal.TEN);
    movement.setLoanMovement(LoanMovement.PAYMENT);

    io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementResponseDto result = Mappers.getMapper(MovementSearchMapper.class).toResponseDto(movement, Map.of(), Map.of());

    assertThat(result.getDetail().getSource().getCode()).isEqualTo(LoanMovement.SOURCE_CODE);
  }
}
