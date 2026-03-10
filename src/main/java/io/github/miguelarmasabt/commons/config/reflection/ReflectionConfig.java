package io.github.miguelarmasabt.commons.config.reflection;

import io.github.miguelarmasabt.personal.finances.auth.signin.dto.response.AuthResponse;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseSaveResponseDto;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseUpdatedResponseDto;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.IncomeSaveResponse;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementSyncResponseDto;
import io.quarkus.runtime.annotations.RegisterForReflection;

// JSON response bodies that Quarkus cannot infer from Jakarta REST method signatures.
@RegisterForReflection(targets = {
    AuthResponse.class,
    ExpenseSaveResponseDto.class,
    MovementSyncResponseDto.class,
    ExpenseUpdatedResponseDto.class,
    IncomeSaveResponse.class,
})
public class ReflectionConfig {
}
