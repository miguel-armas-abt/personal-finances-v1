package io.github.miguelarmasabt.personal.finances.settings;

import io.github.miguelarmasabt.commons.exceptions.UnsupportedCurrencyCodeException;
import io.github.miguelarmasabt.commons.properties.ApplicationProperties;
import io.github.miguelarmasabt.commons.repository.user.UserRepository;
import io.github.miguelarmasabt.commons.repository.user.entity.UserEntity;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyRepository;
import io.github.miguelarmasabt.personal.finances.settings.exceptions.InvalidUserPreferenceException;
import io.github.miguelarmasabt.personal.finances.settings.exceptions.PreferencesAccountNotFoundException;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;

import java.time.ZoneId;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@ApplicationScoped
@RequiredArgsConstructor
public class UserPreferencesService {

  private static final Set<String> IANA_ZONES = ZoneId.getAvailableZoneIds();
  private static final Set<String> SUPPORTED_LANGUAGES = Set.of("en", "es");

  private final UserRepository users;
  private final CurrencyRepository currencies;
  private final ApplicationProperties properties;

  public Uni<Preferences> find(String userId) {
    return users.findByGoogleSub(userId)
        .map(this::requireAccount)
        .map(this::toPreferences);
  }

  public Uni<ZoneId> timeZone(String userId) {
    return find(userId).map(Preferences::timeZone);
  }

  public Uni<Preferences> update(String userId, String timeZone, String currency, String language) {
    if (Objects.nonNull(timeZone) && !isValidZone(timeZone)) {
      return Uni.createFrom().failure(new InvalidUserPreferenceException("timeZone"));
    }
    if (Objects.nonNull(language) && !SUPPORTED_LANGUAGES.contains(language)) {
      return Uni.createFrom().failure(new InvalidUserPreferenceException("language"));
    }

    return validateCurrency(currency)
        .chain(() -> users.updatePreferences(userId, timeZone, currency, language))
        .map(this::requireAccount)
        .map(this::toPreferences);
  }

  private Uni<Void> validateCurrency(String code) {
    if (Objects.isNull(code)) {
      return Uni.createFrom().voidItem();
    }
    return currencies.findEnabledByCode(code)
        .onItem().ifNull().failWith(() -> new UnsupportedCurrencyCodeException(code))
        .replaceWithVoid();
  }

  private UserEntity requireAccount(Optional<UserEntity> user) {
    return user.orElseThrow(PreferencesAccountNotFoundException::new);
  }

  private Preferences toPreferences(UserEntity user) {
    String zone = Objects.requireNonNullElseGet(user.getPreferredTimeZone(),
        () -> properties.business().defaultTimeZone());
    return new Preferences(ZoneId.of(zone), user.getPreferredCurrency(), user.getPreferredLanguage());
  }

  private boolean isValidZone(String zone) {
    return "UTC".equals(zone) || (zone.contains("/") && IANA_ZONES.contains(zone));
  }

  public record Preferences(ZoneId timeZone, String currency, String language) {
  }
}
