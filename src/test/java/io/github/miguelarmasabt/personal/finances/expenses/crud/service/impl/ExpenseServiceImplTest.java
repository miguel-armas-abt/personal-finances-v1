package io.github.miguelarmasabt.personal.finances.expenses.crud.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.miguelarmasabt.commons.properties.ApplicationProperties;
import io.github.miguelarmasabt.personal.finances.commons.movements.service.MovementCurrencyValidator;
import io.github.miguelarmasabt.personal.finances.commons.movements.service.MovementQueryService;
import io.github.miguelarmasabt.commons.properties.business.BusinessProperties;
import io.github.miguelarmasabt.commons.properties.business.expenses.ExpenseProperties;
import io.github.miguelarmasabt.personal.finances.commons.receipts.repository.BankReceiptTemplateRepository;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.CategoryCatalog;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.ExpenseCategoryRepository;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.entity.ExpenseCategoryEntity;
import io.github.miguelarmasabt.personal.finances.commons.movements.dto.params.MovementQueryParams;
import io.github.miguelarmasabt.personal.finances.commons.movements.dto.params.MovementSearchParams;
import io.github.miguelarmasabt.personal.finances.expenses.crud.dto.request.ExpenseSaveRequestDto;
import io.github.miguelarmasabt.personal.finances.expenses.crud.dto.request.ExpenseUpdateRequestDto;
import io.github.miguelarmasabt.personal.finances.commons.movements.mapper.DailyMovementTotalMapper;
import io.github.miguelarmasabt.personal.finances.expenses.crud.mapper.ExpenseSaveMapper;
import io.github.miguelarmasabt.personal.finances.commons.movements.mapper.MovementSearchMapper;
import io.github.miguelarmasabt.personal.finances.expenses.crud.mapper.ExpenseUpdateMapper;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.MovementRepository;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyEntity;
import io.github.miguelarmasabt.personal.finances.catalog.currency.repository.CurrencyRepository;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.criteria.MovementSearchCriteria;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.MovementSnapshot;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseEntity;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseRepository;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.MovementPersistenceMapper;
import io.github.miguelarmasabt.personal.finances.commons.movements.repository.CursorEncoder;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementResponseDto;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseSaveResponseDto;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.MovementSearchResponseDto;
import io.github.miguelarmasabt.tools.JsonSerializer;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ExpenseServiceImplTest {

  private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper().findAndRegisterModules();
  private static final JsonSerializer JSON_SERIALIZER = new JsonSerializer(OBJECT_MAPPER);

  private static final String OWNER_ID = "user-001";
  private static final String EXPENSE_ID = "64f0f7a9a0f1b2c3d4e5f601";
  private static final String CATEGORY_ID = "64f0f7a9a0f1b2c3d4e5f609";
  private static final Instant EXPENSE_DATE = Instant.parse("2026-07-10T15:30:00Z");
  private static final int PAGE_SIZE = 2;

  @Test
  @DisplayName("Given a valid expense save request, when saving the expense, then return the saved expense ID")
  void givenValidExpenseSaveRequest_WhenSaveExpense_ThenReturnSavedExpenseId() {
    // Arrange
    ExpenseRepository repository = Mock.expenseRepository();
    ExpenseServiceImpl service = Mock.expenseService(repository);
    ExpenseSaveRequestDto request = JSON_SERIALIZER.readElementFromFile(
        "fixtures/expenses/crud/ExpenseSaveRequestDto.json",
        ExpenseSaveRequestDto.class
    );

    when(repository.save(any(ExpenseEntity.class)))
        .thenReturn(Uni.createFrom().item(EXPENSE_ID));

    // Act
    ExpenseSaveResponseDto actual = service.saveExpense(OWNER_ID, request)
        .await()
        .indefinitely();

    // Assert
    ArgumentCaptor<ExpenseEntity> expenseCaptor = ArgumentCaptor.forClass(ExpenseEntity.class);

    verify(repository).save(expenseCaptor.capture());

    assertThat(actual.getExpenseId()).isEqualTo(EXPENSE_ID);
    assertThat(expenseCaptor.getValue())
        .usingRecursiveComparison()
        .ignoringFields("id")
        .isEqualTo(manualExpense());
  }

  @Test
  @DisplayName("Given a valid expense update request, when updating the expense, then update it by ID")
  void givenValidExpenseUpdateRequest_WhenUpdateExpense_ThenUpdateExpenseById() {
    // Arrange
    ExpenseRepository repository = Mock.expenseRepository();
    ExpenseServiceImpl service = Mock.expenseService(repository);
    ExpenseUpdateRequestDto request = JSON_SERIALIZER.readElementFromFile(
        "fixtures/expenses/crud/ExpenseUpdateRequestDto.json",
        ExpenseUpdateRequestDto.class
    );

    when(repository.findByIdForUser(OWNER_ID, EXPENSE_ID)).thenReturn(Uni.createFrom().item(explicitExpense()));
    when(repository.updateById(eq(EXPENSE_ID), any(ExpenseEntity.class)))
        .thenReturn(Uni.createFrom().voidItem());

    // Act
    Void actual = service.updateExpense(OWNER_ID, EXPENSE_ID, request)
        .await()
        .indefinitely();

    // Assert
    ArgumentCaptor<ExpenseEntity> expenseCaptor = ArgumentCaptor.forClass(ExpenseEntity.class);

    verify(repository).updateById(eq(EXPENSE_ID), expenseCaptor.capture());

    assertThat(actual).isNull();
    assertThat(expenseCaptor.getValue().getDetail().getCategoryId()).isNull();
    assertThat(expenseCaptor.getValue())
        .usingRecursiveComparison()
        .ignoringFields("id", "gmailMessageId", "detail.source", "detail.category", "detail.categoryId")
        .isEqualTo(manualExpense());
  }

  @Test
  @DisplayName("Given a valid expense ID, when deleting the expense, then delete it by ID")
  void givenValidExpenseId_WhenDeleteExpense_ThenDeleteExpenseById() {
    // Arrange
    ExpenseRepository repository = Mock.expenseRepository();
    ExpenseServiceImpl service = Mock.expenseService(repository);

    when(repository.deleteByIdForUser(OWNER_ID, EXPENSE_ID))
        .thenReturn(Uni.createFrom().voidItem());

    // Act
    Void actual = service.deleteExpense(OWNER_ID, EXPENSE_ID)
        .await()
        .indefinitely();

    // Assert
    verify(repository).deleteByIdForUser(OWNER_ID, EXPENSE_ID);

    assertThat(actual).isNull();
  }

  @Test
  @DisplayName("Given expense query params, when searching expenses, then return matching expenses")
  void givenMovementQueryParams_WhenSearchExpenses_ThenReturnMatchingExpenses() {
    // Arrange
    MovementRepository repository = Mock.movementRepository();
    MovementQueryService service = Mock.queryService(repository);
    MovementQueryParams params = JSON_SERIALIZER.readElementFromFile(
        "fixtures/expenses/crud/MovementQueryParams.json",
        MovementQueryParams.class
    );
    MovementSnapshot expense = expenseEntity();

    when(repository.search(any(MovementSearchCriteria.class)))
        .thenReturn(Multi.createFrom().item(expense));

    // Act
    List<MovementResponseDto> actual = service.searchMovements(OWNER_ID, params)
        .collect()
        .asList()
        .await()
        .indefinitely();

    // Assert
    ArgumentCaptor<MovementSearchCriteria> criteriaCaptor = ArgumentCaptor.forClass(MovementSearchCriteria.class);

    verify(repository).search(criteriaCaptor.capture());

    assertThat(criteriaCaptor.getValue())
        .usingRecursiveComparison()
        .isEqualTo(expenseSearchCriteria());
    assertThat(actual)
        .singleElement()
        .satisfies(response -> {
          assertThat(response.getId()).isEqualTo(EXPENSE_ID);
          assertThat(response.getCurrency().getCode()).isEqualTo("PEN");
          assertThat(response.getCurrency().getSymbol()).isEqualTo("S/");
          assertThat(response.getDetail().getRecipient()).isEqualTo("Coffee Shop");
          assertThat(response.getAmount()).isEqualTo("25.50");
        });
  }

  @Test
  @DisplayName("Given search params without cursor, when searching by cursor pagination, then return the first page")
  void givenSearchParamsWithoutCursor_WhenSearchExpensesByCursorPagination_ThenReturnFirstPage() {
    // Arrange
    MovementRepository repository = Mock.movementRepository();
    MovementQueryService service = Mock.queryService(repository);
    MovementSearchParams params = JSON_SERIALIZER.readElementFromFile(
        "fixtures/expenses/crud/MovementSearchParams.json",
        MovementSearchParams.class
    );
    MovementSnapshot expense = expenseEntity();

    when(repository.searchBySortPagination(any(MovementSearchCriteria.class), eq(PAGE_SIZE), eq(null)))
        .thenReturn(Multi.createFrom().item(expense));

    // Act
    MovementSearchResponseDto actual = service.searchMovementsByCursorPagination(OWNER_ID, params)
        .await()
        .indefinitely();

    // Assert
    ArgumentCaptor<MovementSearchCriteria> criteriaCaptor = ArgumentCaptor.forClass(MovementSearchCriteria.class);

    verify(repository).searchBySortPagination(criteriaCaptor.capture(), eq(PAGE_SIZE), eq(null));

    assertThat(criteriaCaptor.getValue())
        .usingRecursiveComparison()
        .isEqualTo(expenseSearchCriteria());
    assertThat(actual.getMovements())
        .singleElement()
        .extracting(MovementResponseDto::getId)
        .isEqualTo(EXPENSE_ID);
    assertThat(actual.getNextCursor()).isNull();
  }

  @Test
  @DisplayName("Given exactly one full page and no more results, when searching, then do not return a cursor")
  void givenExactlyPageSizeExpenses_WhenSearchExpensesByCursorPagination_ThenReturnNoCursor() {
    // Arrange
    MovementRepository repository = Mock.movementRepository();
    MovementQueryService service = Mock.queryService(repository);
    MovementSearchParams params = JSON_SERIALIZER.readElementFromFile(
        "fixtures/expenses/crud/MovementSearchParams.json",
        MovementSearchParams.class
    );
    MovementSnapshot firstExpense = expenseEntity("64f0f7a9a0f1b2c3d4e5f604");
    MovementSnapshot secondExpense = expenseEntity("64f0f7a9a0f1b2c3d4e5f603");
    when(repository.searchBySortPagination(any(MovementSearchCriteria.class), eq(PAGE_SIZE), eq(null)))
        .thenReturn(Multi.createFrom().items(firstExpense, secondExpense));

    // Act
    MovementSearchResponseDto actual = service.searchMovementsByCursorPagination(OWNER_ID, params)
        .await()
        .indefinitely();

    // Assert
    assertThat(actual.getMovements())
        .extracting(MovementResponseDto::getId)
        .containsExactly(firstExpense.getId().toString(), secondExpense.getId().toString());
    assertThat(actual.getNextCursor()).isNull();
  }

  @Test
  @DisplayName("Given a cursor and another page, when searching, then return a bounded page and an encoded cursor")
  void givenSearchParamsWithCursor_WhenSearchExpensesByCursorPagination_ThenDecodeCursor() {
    // Arrange
    MovementRepository repository = Mock.movementRepository();
    MovementQueryService service = Mock.queryService(repository);
    ObjectId cursorId = new ObjectId("64f0f7a9a0f1b2c3d4e5f699");
    MovementSearchParams params = JSON_SERIALIZER.readElementFromFile(
        "fixtures/expenses/crud/MovementSearchParams.json",
        MovementSearchParams.class
    );
    params.setEncodedCursor(CursorEncoder.encode(EXPENSE_DATE, cursorId));
    MovementSnapshot firstExpense = expenseEntity("64f0f7a9a0f1b2c3d4e5f604");
    MovementSnapshot secondExpense = expenseEntity("64f0f7a9a0f1b2c3d4e5f603");
    MovementSnapshot extraExpense = expenseEntity("64f0f7a9a0f1b2c3d4e5f602");

    when(repository.searchBySortPagination(any(MovementSearchCriteria.class), eq(PAGE_SIZE), any(CursorEncoder.Cursor.class)))
        .thenReturn(Multi.createFrom().items(firstExpense, secondExpense, extraExpense));

    // Act
    MovementSearchResponseDto actual = service.searchMovementsByCursorPagination(OWNER_ID, params)
        .await()
        .indefinitely();

    // Assert
    ArgumentCaptor<CursorEncoder.Cursor> cursorCaptor = ArgumentCaptor.forClass(CursorEncoder.Cursor.class);

    verify(repository).searchBySortPagination(any(MovementSearchCriteria.class), eq(PAGE_SIZE), cursorCaptor.capture());

    assertThat(cursorCaptor.getValue().date()).isEqualTo(EXPENSE_DATE);
    assertThat(cursorCaptor.getValue().id()).isEqualTo(cursorId);
    assertThat(actual.getMovements())
        .extracting(MovementResponseDto::getId)
        .containsExactly(firstExpense.getId().toString(), secondExpense.getId().toString());
    assertThat(actual.getNextCursor())
        .isEqualTo(CursorEncoder.encode(secondExpense.getDate(), secondExpense.getId()));
    CursorEncoder.Cursor nextCursor = CursorEncoder.decode(actual.getNextCursor());
    assertThat(nextCursor.date()).isEqualTo(secondExpense.getDate());
    assertThat(nextCursor.id()).isEqualTo(secondExpense.getId());
  }

  private static MovementSearchCriteria expenseSearchCriteria() {
    MovementSearchCriteria criteria = new MovementSearchCriteria();
    criteria.setOwnerId(OWNER_ID);
    criteria.setRecipient("Coffee Shop");
    criteria.setCategoryId(CATEGORY_ID);
    criteria.setCurrency("PEN");
    criteria.setFrom(Instant.parse("2026-07-01T00:00:00Z"));
    criteria.setTo(Instant.parse("2026-07-10T00:00:00Z"));
    return criteria;
  }

  private static ExpenseEntity explicitExpense() {
    return new MovementPersistenceMapper().toExpense(expenseEntity());
  }

  private static ExpenseEntity manualExpense() {
    ExpenseEntity expense = explicitExpense();
    expense.setGmailMessageId(null);
    expense.getDetail().setRecipient(null);
    return expense;
  }

  private static MovementSnapshot expenseEntity() {
    return expenseEntity(EXPENSE_ID);
  }

  private static MovementSnapshot expenseEntity(String expenseId) {
    MovementSnapshot.Detail detail = new MovementSnapshot.Detail(
        "Food",
        CATEGORY_ID,
        "Latte",
        "Coffee Shop",
        "MANUAL"
    );

    return new MovementSnapshot(
        new ObjectId(expenseId),
        OWNER_ID,
        "gmail-message-001",
        EXPENSE_DATE,
        detail,
        "PEN",
        new BigDecimal("25.50")
    );
  }

  @NoArgsConstructor(access = AccessLevel.PRIVATE)
  static final class Mock {

    static ExpenseServiceImpl expenseService(ExpenseRepository repository) {
      ExpenseSaveMapper saveMapper = Mappers.getMapper(ExpenseSaveMapper.class);
      ExpenseUpdateMapper updateMapper = Mappers.getMapper(ExpenseUpdateMapper.class);
      CurrencyRepository currencies = Mockito.mock(CurrencyRepository.class);
      CurrencyEntity pen = new CurrencyEntity();
      pen.setCode("PEN");
      pen.setSymbol("S/");
      pen.setEnabled(true);
      pen.setDefaultCurrency(true);
      CurrencyEntity usd = new CurrencyEntity();
      usd.setCode("USD");
      usd.setSymbol("$");
      usd.setEnabled(true);
      pen.setDecimalPrecision(2);
      usd.setDecimalPrecision(2);
      when(currencies.findEnabled()).thenReturn(Uni.createFrom().item(List.of(pen, usd)));
      when(currencies.findEnabledByCode("PEN")).thenReturn(Uni.createFrom().item(pen));
      when(currencies.findEnabledByCode("USD")).thenReturn(Uni.createFrom().item(usd));
      ExpenseCategoryRepository categories = Mockito.mock(ExpenseCategoryRepository.class);
      ExpenseCategoryEntity category = new ExpenseCategoryEntity();
      category.setId(new ObjectId(CATEGORY_ID));
      category.setName("Food");
      when(categories.findCatalog(OWNER_ID)).thenReturn(Uni.createFrom().item(new CategoryCatalog(List.of(category))));
      return new ExpenseServiceImpl(repository, saveMapper, updateMapper,
          new MovementCurrencyValidator(currencies), categories);
    }

    static MovementQueryService queryService(MovementRepository repository) {
      BankReceiptTemplateRepository templates = Mockito.mock(BankReceiptTemplateRepository.class);
      when(templates.findEnabled()).thenReturn(Uni.createFrom().item(List.of()));
      CurrencyRepository currencies = Mockito.mock(CurrencyRepository.class);
      CurrencyEntity pen = new CurrencyEntity();
      pen.setCode("PEN");
      pen.setSymbol("S/");
      CurrencyEntity usd = new CurrencyEntity();
      usd.setCode("USD");
      usd.setSymbol("$");
      when(currencies.findEnabled()).thenReturn(Uni.createFrom().item(List.of(pen, usd)));
      return new MovementQueryService(repository, Mappers.getMapper(MovementSearchMapper.class),
          new DailyMovementTotalMapper(), applicationProperties(), templates, currencies, null);
    }

    static ExpenseRepository expenseRepository() {
      return Mockito.mock(ExpenseRepository.class);
    }

    static MovementRepository movementRepository() {
      return Mockito.mock(MovementRepository.class);
    }

    static ApplicationProperties applicationProperties() {
      ApplicationProperties properties = Mockito.mock(ApplicationProperties.class);
      BusinessProperties businessProperties = Mockito.mock(BusinessProperties.class);
      ExpenseProperties expenseProperties = Mockito.mock(ExpenseProperties.class);
      ExpenseProperties.SearchCriteria searchCriteria = Mockito.mock(ExpenseProperties.SearchCriteria.class);

      when(properties.business()).thenReturn(businessProperties);
      when(businessProperties.expenses()).thenReturn(expenseProperties);
      when(expenseProperties.searchCriteria()).thenReturn(searchCriteria);
      when(searchCriteria.pageSize()).thenReturn(PAGE_SIZE);

      return properties;
    }
  }
}
