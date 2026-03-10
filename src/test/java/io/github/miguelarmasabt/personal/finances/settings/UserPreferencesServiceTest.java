package io.github.miguelarmasabt.personal.finances.settings;

import io.github.miguelarmasabt.commons.exceptions.UnsupportedCurrencyCodeException;
import io.github.miguelarmasabt.commons.properties.ApplicationProperties;
import io.github.miguelarmasabt.commons.properties.business.BusinessProperties;
import io.github.miguelarmasabt.commons.repository.user.UserRepository;
import io.github.miguelarmasabt.commons.repository.user.entity.UserEntity;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyRepository;
import io.github.miguelarmasabt.personal.finances.settings.exceptions.InvalidUserPreferenceException;
import io.github.miguelarmasabt.personal.finances.settings.exceptions.PreferencesAccountNotFoundException;
import io.smallrye.mutiny.Uni;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class UserPreferencesServiceTest {

  private static final String ACCOUNT = "106114000000000000001";

  @Test
  @DisplayName("Given an account without preferences, when reading preferences, then use the configured zone and leave optional choices unset")
  void givenAccountWithoutPreferences_WhenReading_ThenResolveConfiguredTimeZone() {
    Mock mock = new Mock();
    when(mock.users.findByGoogleSub(ACCOUNT)).thenReturn(Uni.createFrom().item(Optional.of(new UserEntity())));

    var response = mock.service.find(ACCOUNT).await().indefinitely();

    assertThat(response.timeZone()).isEqualTo(ZoneId.of("America/Lima"));
    assertThat(response.currency()).isNull();
    assertThat(response.language()).isNull();
  }

  @Test
  @DisplayName("Given other saved preferences, when changing only the time zone, then preserve the omitted choices")
  void givenSavedPreferences_WhenChangingZone_ThenKeepCurrencyAndLanguage() {
    Mock mock = new Mock();
    UserEntity user = new UserEntity();
    user.setPreferredTimeZone("Asia/Tokyo");
    user.setPreferredCurrency("USD");
    user.setPreferredLanguage("en");
    when(mock.users.updatePreferences(ACCOUNT, "Asia/Tokyo", null, null))
        .thenReturn(Uni.createFrom().item(Optional.of(user)));

    var response = mock.service.update(ACCOUNT, "Asia/Tokyo", null, null).await().indefinitely();

    assertThat(response.timeZone()).isEqualTo(ZoneId.of("Asia/Tokyo"));
    assertThat(response.currency()).isEqualTo("USD");
    assertThat(response.language()).isEqualTo("en");
    verify(mock.users).updatePreferences(ACCOUNT, "Asia/Tokyo", null, null);
    verifyNoInteractions(mock.currencies);
  }

  @ParameterizedTest
  @ValueSource(strings = {"Bad/Location", "GMT+02:00", "EST", ""})
  @DisplayName("Given an invalid zone, when updating preferences, then reject the request before writing")
  void givenInvalidZone_WhenUpdating_ThenAvoidWrite(String zone) {
    Mock mock = new Mock();
    assertThatThrownBy(() -> mock.service.update(ACCOUNT, zone, null, null).await().indefinitely())
        .isInstanceOf(InvalidUserPreferenceException.class);
    verifyNoInteractions(mock.users, mock.currencies);
  }

  @Test
  @DisplayName("Given an unsupported language or currency, when updating preferences, then reject the entire patch")
  void givenUnsupportedChoice_WhenUpdating_ThenFailAtomically() {
    Mock mock = new Mock();
    when(mock.currencies.findEnabledByCode("JPY")).thenReturn(Uni.createFrom().nullItem());
    assertThatThrownBy(() -> mock.service.update(ACCOUNT, "Asia/Tokyo", null, "ja")
        .await().indefinitely()).isInstanceOf(InvalidUserPreferenceException.class);
    assertThatThrownBy(() -> mock.service.update(ACCOUNT, "Asia/Tokyo", "JPY", null)
        .await().indefinitely()).isInstanceOf(UnsupportedCurrencyCodeException.class);
    verifyNoInteractions(mock.users);
  }

  @Test
  @DisplayName("Given an enabled currency, when updating preferences, then validate it and return the saved value")
  void givenEnabledCurrency_WhenUpdating_ThenReturnSavedCurrency() {
    Mock mock = new Mock();
    UserEntity user = new UserEntity();
    user.setPreferredCurrency("USD");
    when(mock.currencies.findEnabledByCode("USD")).thenReturn(Uni.createFrom().item(new CurrencyEntity()));
    when(mock.users.updatePreferences(ACCOUNT, null, "USD", null))
        .thenReturn(Uni.createFrom().item(Optional.of(user)));
    assertThat(mock.service.update(ACCOUNT, null, "USD", null).await().indefinitely().currency())
        .isEqualTo("USD");
    verify(mock.currencies).findEnabledByCode("USD");
  }

  @Test
  @DisplayName("Given an unknown account, when reading preferences, then fail without using another account")
  void givenUnknownAccount_WhenReading_ThenFail() {
    Mock mock = new Mock();
    when(mock.users.findByGoogleSub(ACCOUNT)).thenReturn(Uni.createFrom().item(Optional.empty()));
    assertThatThrownBy(() -> mock.service.find(ACCOUNT).await().indefinitely())
        .isInstanceOf(PreferencesAccountNotFoundException.class);
  }

  private static final class Mock {

    final UserRepository users = mock(UserRepository.class);
    final CurrencyRepository currencies = mock(CurrencyRepository.class);
    final UserPreferencesService service;

    Mock() {
      ApplicationProperties properties = mock(ApplicationProperties.class);
      BusinessProperties business = mock(BusinessProperties.class);
      when(properties.business()).thenReturn(business);
      when(business.defaultTimeZone()).thenReturn("America/Lima");
      service = new UserPreferencesService(users, currencies, properties);
    }
  }
}
