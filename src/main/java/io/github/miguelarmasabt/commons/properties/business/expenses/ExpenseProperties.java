package io.github.miguelarmasabt.commons.properties.business.expenses;

import io.smallrye.config.WithDefault;
import jakarta.validation.constraints.Positive;

public interface ExpenseProperties {

  SearchCriteria searchCriteria();

  Sync sync();

  Categories categories();

  interface Categories {
    @Positive
    int assignmentLookbackDays();
  }

  interface SearchCriteria {
    @WithDefault("20")
    Integer pageSize();
  }

  interface Sync {
    @WithDefault("30")
    Long initialCheckpointLookbackDays();
  }
}
