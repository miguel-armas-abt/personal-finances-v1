package io.github.miguelarmasabt.personal.finances.commons.movements.mapper;

import io.github.miguelarmasabt.commons.constants.CurrencyConstants;
import io.github.miguelarmasabt.commons.utils.DateUtil;
import io.github.miguelarmasabt.config.MappingConfig;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.personal.finances.commons.movements.model.LoanMovement;
import io.github.miguelarmasabt.personal.finances.commons.movements.dto.params.MovementQueryParams;
import io.github.miguelarmasabt.personal.finances.commons.movements.dto.params.MovementSearchParams;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.criteria.MovementSearchCriteria;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.MovementSnapshot;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.CursorEncoder;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementResponseCurrency;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementResponseDto;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementResponseSource;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementSearchResponseDto;
import org.apache.commons.lang3.StringUtils;
import org.mapstruct.AfterMapping;
import org.mapstruct.BeanMapping;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.Named;
import org.mapstruct.NullValueMappingStrategy;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Mapper(config = MappingConfig.class, imports = {MovementResponseCurrency.class})
public interface MovementSearchMapper {

  @Named("toInstant")
  static Instant toInstant(String date) {
    return Optional.ofNullable(date)
        .map(d -> DateUtil.toInstantAtTime(date))
        .orElse(null);
  }

  @BeanMapping(nullValueMappingStrategy = NullValueMappingStrategy.RETURN_DEFAULT)
  MovementSearchParams toSearchParams(String recipient, String text, String categoryId, String currency, String from, String to, String encodedCursor);

  MovementQueryParams toQueryParams(String recipient, String categoryId, String currency, String from, String to);

  default MovementSearchCriteria withCategoryId(MovementSearchCriteria criteria, String categoryId) {
    return new MovementSearchCriteria(criteria.getOwnerId(), criteria.getRecipient(), criteria.getText(), criteria.getCurrency(),
        criteria.getFrom(), criteria.getTo(), categoryId, criteria.isIncludeUndated(), criteria.getDirection());
  }

  default MovementSearchParams toSearchParams(String recipient, String text, String categoryId, String currency, String from,
      String to, String encodedCursor, Boolean includeUndated,
      io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.TransactionScope direction) {
    MovementSearchParams params = toSearchParams(recipient, text, categoryId, currency, from, to, encodedCursor);
    params.setIncludeUndated(Boolean.TRUE.equals(includeUndated));
    if (direction != null) {
      params.setDirection(io.github.miguelarmasabt.personal.finances.commons.movements.model.TransactionScope.valueOf(direction.name()));
    }
    return params;
  }

  @Mapping(target = "ownerId", source = "ownerId")
  @Mapping(target = "from", source = "params.from", qualifiedByName = "toInstant")
  @Mapping(target = "to", source = "params.to", qualifiedByName = "toInstant")
  MovementSearchCriteria toSearchCriteria(String ownerId, MovementQueryParams params);

  @Mapping(target = "id", expression = "java(expense.getId().toString())")
  @Mapping(target = "date", source = "expense.date")
  @Mapping(target = "direction", source = "expense.direction", defaultValue = "EXPENSE")
  @Mapping(target = "currency", ignore = true)
  @Mapping(target = "detail.source", ignore = true)
  @Mapping(target = "detail.recipient", ignore = true)
  MovementResponseDto toResponseDto(MovementSnapshot expense,
                                   @Context Map<String, String> sourceDescriptions,
                                   @Context Map<String, CurrencyEntity> currencies);

  @AfterMapping
  default void setResponseSource(MovementSnapshot expense, @Context Map<String, String> sourceDescriptions,
                                 @Context Map<String, CurrencyEntity> currencies,
                                 @MappingTarget MovementResponseDto response) {
    String currencyCode = Optional.ofNullable(expense.getCurrency())
        .filter(value -> !value.isBlank())
        .orElse(CurrencyConstants.UNKNOWN);
    MovementResponseCurrency currency = new MovementResponseCurrency();
    currency.setCode(currencyCode);
    Optional.ofNullable(currencies.get(currencyCode)).map(CurrencyEntity::getSymbol).ifPresent(currency::setSymbol);
    response.setCurrency(currency);

    if (expense.getDetail() != null && response.getDetail() != null) {
      String code = Optional.ofNullable(expense.getDetail().getSource())
          .filter(StringUtils::isNotBlank)
          .orElseGet(() -> expense.getLoanMovement() == null ? null : LoanMovement.SOURCE_CODE);
      MovementResponseSource source = new MovementResponseSource();
      source.setCode(code);
      source.setShortDescription(code == null ? null : sourceDescriptions.getOrDefault(code, code));
      response.getDetail().setSource(source);
      if (StringUtils.isNotBlank(expense.getGmailMessageId())) {
        response.getDetail().setRecipient(expense.getDetail().getRecipient());
      }
    }
  }

  default MovementSearchResponseDto toSearchResponseDto(List<MovementSnapshot> expenses, int limit,
                                                        Map<String, String> sourceDescriptions,
                                                        Map<String, CurrencyEntity> currencies) {
    boolean hasMore = expenses.size() > limit;
    List<MovementSnapshot> page = hasMore ? expenses.subList(0, limit) : expenses;
    List<MovementResponseDto> data = page.stream()
        .map(expense -> toResponseDto(expense, sourceDescriptions, currencies))
        .toList();

    String nextCursor = null;

    if (hasMore) {
      MovementSnapshot lastExpense = page.getLast();
      nextCursor = CursorEncoder.encode(lastExpense.getDate(), lastExpense.getId());
    }

    MovementSearchResponseDto response = new MovementSearchResponseDto();
    response.setMovements(data);
    response.setNextCursor(nextCursor);
    return response;
  }
}
