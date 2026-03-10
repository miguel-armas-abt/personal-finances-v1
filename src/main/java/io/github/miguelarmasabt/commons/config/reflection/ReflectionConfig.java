package io.github.miguelarmasabt.commons.config.reflection;

import io.github.miguelarmasabt.personal.finances.auth.signin.dto.response.AuthResponse;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseRefreshResponseDto;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseSaveResponseDto;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseUpdatedResponseDto;
import io.quarkus.runtime.annotations.RegisterForReflection;

//POJOs not referenced by JPA entities or JAX-RS endpoints
@RegisterForReflection(targets = {
    //Jackson
    AuthResponse.class,
    ExpenseSaveResponseDto.class,
    ExpenseRefreshResponseDto.class,
    ExpenseUpdatedResponseDto.class,
})
public class ReflectionConfig {
}
