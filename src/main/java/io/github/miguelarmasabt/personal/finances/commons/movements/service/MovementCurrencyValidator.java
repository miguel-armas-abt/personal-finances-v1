package io.github.miguelarmasabt.personal.finances.commons.movements.service;

import io.github.miguelarmasabt.commons.exceptions.CurrencyPrecisionExceededException;
import io.github.miguelarmasabt.commons.exceptions.UnsupportedCurrencyCodeException;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyRepository;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

@ApplicationScoped
@RequiredArgsConstructor
public class MovementCurrencyValidator {

  private final CurrencyRepository currencyRepository;

  public Uni<CurrencyEntity> validate(String code, BigDecimal amount) {
    if (Objects.isNull(code) || code.isBlank()) {
      return Uni.createFrom().failure(new UnsupportedCurrencyCodeException(code));
    }
    String normalized = code.trim().toUpperCase(Locale.ROOT);
    return currencyRepository.findEnabledByCode(normalized)
        .onItem().ifNull().failWith(() -> new UnsupportedCurrencyCodeException(normalized))
        .invoke(currency -> {
          int scale = Optional.ofNullable(amount).map(BigDecimal::stripTrailingZeros).map(BigDecimal::scale).orElse(0);
          if (scale > currency.getDecimalPrecision()) {
            throw new CurrencyPrecisionExceededException(normalized, currency.getDecimalPrecision());
          }
        });
  }

}
