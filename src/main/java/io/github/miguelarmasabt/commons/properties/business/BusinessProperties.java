package io.github.miguelarmasabt.commons.properties.business;

import io.github.miguelarmasabt.commons.properties.business.expenses.ExpenseProperties;
import io.smallrye.config.WithDefault;

public interface BusinessProperties {

  ExpenseProperties expenses();

  @WithDefault("America/Lima")
  String defaultTimeZone();
}
