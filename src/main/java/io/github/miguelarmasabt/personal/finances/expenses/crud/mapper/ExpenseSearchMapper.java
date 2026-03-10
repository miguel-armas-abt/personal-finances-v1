package io.github.miguelarmasabt.personal.finances.expenses.crud.mapper;

import io.github.miguelarmasabt.commons.constants.CurrencyConstants;
import io.github.miguelarmasabt.commons.utils.DateUtil;
import io.github.miguelarmasabt.config.MappingConfig;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.personal.finances.expenses.crud.dto.params.ExpenseQueryParams;
import io.github.miguelarmasabt.personal.finances.expenses.crud.dto.params.ExpenseSearchParams;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.criteria.ExpenseSearchCriteria;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.entity.ExpenseEntity;
import io.github.miguelarmasabt.personal.finances.expenses.crud.utils.CursorEncoder;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseResponseCurrency;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseResponseDto;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseResponseSource;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseSearchResponseDto;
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

@Mapper(config = MappingConfig.class, imports = {ExpenseResponseCurrency.class})
public interface ExpenseSearchMapper {

  @Named("toInstant")
  static Instant toInstant(String date) {
    return Optional.ofNullable(date)
        .map(d -> DateUtil.toInstantAtTime(date))
        .orElse(null);
  }

  @BeanMapping(nullValueMappingStrategy = NullValueMappingStrategy.RETURN_DEFAULT)
  ExpenseSearchParams toSearchParams(String recipient, String categoryId, String currency, String from, String to, String encodedCursor);

  ExpenseQueryParams toQueryParams(String recipient, String categoryId, String currency, String from, String to);

  @Mapping(target = "ownerId", source = "ownerId")
  @Mapping(target = "from", source = "params.from", qualifiedByName = "toInstant")
  @Mapping(target = "to", source = "params.to", qualifiedByName = "toInstant")
  ExpenseSearchCriteria toSearchCriteria(String ownerId, ExpenseQueryParams params);

  @Mapping(target = "id", expression = "java(expense.getId().toString())")
  @Mapping(target = "date", source = "expense.date")
  @Mapping(target = "currency", ignore = true)
  @Mapping(target = "detail.source", ignore = true)
  @Mapping(target = "detail.recipient", ignore = true)
  ExpenseResponseDto toResponseDto(ExpenseEntity expense,
                                   @Context Map<String, String> sourceDescriptions,
                                   @Context Map<String, CurrencyEntity> currencies);

  @AfterMapping
  default void setResponseSource(ExpenseEntity expense, @Context Map<String, String> sourceDescriptions,
                                 @Context Map<String, CurrencyEntity> currencies,
                                 @MappingTarget ExpenseResponseDto response) {
    String currencyCode = Optional.ofNullable(expense.getCurrency())
        .filter(value -> !value.isBlank())
        .orElse(CurrencyConstants.UNKNOWN);
    ExpenseResponseCurrency currency = new ExpenseResponseCurrency();
    currency.setCode(currencyCode);
    Optional.ofNullable(currencies.get(currencyCode)).map(CurrencyEntity::getSymbol).ifPresent(currency::setSymbol);
    response.setCurrency(currency);

    if (expense.getDetail() != null && response.getDetail() != null) {
      String code = expense.getDetail().getSource();
      ExpenseResponseSource source = new ExpenseResponseSource();
      source.setCode(code);
      source.setShortDescription(sourceDescriptions.getOrDefault(code, code));
      response.getDetail().setSource(source);
      if (StringUtils.isNotBlank(expense.getGmailMessageId())) {
        response.getDetail().setRecipient(expense.getDetail().getRecipient());
      }
    }
  }

  default ExpenseSearchResponseDto toSearchResponseDto(List<ExpenseEntity> expenses, int limit,
                                                        Map<String, String> sourceDescriptions,
                                                        Map<String, CurrencyEntity> currencies) {
    boolean hasMore = expenses.size() > limit;
    List<ExpenseEntity> page = hasMore ? expenses.subList(0, limit) : expenses;
    List<ExpenseResponseDto> data = page.stream()
        .map(expense -> toResponseDto(expense, sourceDescriptions, currencies))
        .toList();

    String nextCursor = null;

    if (hasMore) {
      ExpenseEntity lastExpense = page.getLast();
      nextCursor = CursorEncoder.encode(lastExpense.getDate(), lastExpense.getId());
    }

    ExpenseSearchResponseDto response = new ExpenseSearchResponseDto();
    response.setExpenses(data);
    response.setNextCursor(nextCursor);
    return response;
  }
}
