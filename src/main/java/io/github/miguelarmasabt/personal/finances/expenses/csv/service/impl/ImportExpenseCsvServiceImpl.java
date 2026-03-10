package io.github.miguelarmasabt.personal.finances.expenses.csv.service.impl;

import com.univocity.parsers.csv.CsvParser;
import com.univocity.parsers.csv.CsvParserSettings;
import io.github.miguelarmasabt.commons.config.csv.CsvConfig;
import io.github.miguelarmasabt.commons.properties.ApplicationProperties;
import io.github.miguelarmasabt.personal.finances.expenses.categories.mapper.ExpenseCategoryLinkMapper;
import io.github.miguelarmasabt.personal.finances.expenses.categories.repository.ExpenseCategoryRepository;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseRepository;
import io.github.miguelarmasabt.personal.finances.expenses.crud.repository.ExpenseEntity;
import io.github.miguelarmasabt.personal.finances.expenses.csv.dto.ExpenseCsvRowDto;
import io.github.miguelarmasabt.personal.finances.expenses.csv.exceptions.MalformedCsvException;
import io.github.miguelarmasabt.personal.finances.expenses.csv.helper.ImportExpenseCsvValidator;
import io.github.miguelarmasabt.personal.finances.expenses.csv.helper.ImportExpenseRowProcessor;
import io.github.miguelarmasabt.personal.finances.expenses.csv.mapper.ImportExpenseCsvMapper;
import io.github.miguelarmasabt.personal.finances.expenses.csv.service.ImportExpenseCsvService;
import io.github.miguelarmasabt.validations.BodyConstraintValidator;
import io.quarkus.mongodb.panache.common.reactive.Panache;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.infrastructure.Infrastructure;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import org.jboss.resteasy.reactive.multipart.FileUpload;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

@RequiredArgsConstructor
@ApplicationScoped
public class ImportExpenseCsvServiceImpl implements ImportExpenseCsvService {

  private final ExpenseRepository expenseRepository;
  private final ExpenseCategoryRepository categoryRepository;
  private final ImportExpenseCsvMapper csvMapper;
  private final BodyConstraintValidator validator;
  private final ApplicationProperties properties;

  @Override
  public Uni<Void> importCsv(String ownerId, FileUpload file) {
    return Uni.createFrom()
        .item(() -> parseAndValidateRows(ownerId, file))
        .runSubscriptionOn(Infrastructure.getDefaultWorkerPool())
        .onItem().transformToMulti(Multi.createFrom()::iterable)
        .onItem().transformToUniAndConcatenate(row -> validator.validateAndGet(row)
            .map(valid -> csvMapper.toExpense(ownerId, valid)))
        .collect().asList()
        .flatMap(entities -> persistAllOrNothingInTransaction(ownerId, entities));
  }

  private List<ExpenseCsvRowDto> parseAndValidateRows(String ownerId, FileUpload file) {
    ImportExpenseCsvValidator.validateImportFile(ownerId, file);

    ImportExpenseRowProcessor rowProcessor = new ImportExpenseRowProcessor();
    CsvParserSettings settings = CsvConfig.createParserSettings(rowProcessor);

    try (Reader reader = Files.newBufferedReader(file.uploadedFile(), StandardCharsets.UTF_8)) {
      CsvParser parser = new CsvParser(settings);
      parser.parse(reader);

      ImportExpenseCsvValidator.validateHeaders(rowProcessor.getHeaders());

      return rowProcessor.getRows();
    } catch (IOException exception) {
      throw new MalformedCsvException(exception);
    }
  }

  private Uni<Void> persistAllOrNothingInTransaction(String ownerId, List<ExpenseEntity> entities) {
    if (entities.isEmpty()) {
      return Uni.createFrom().voidItem();
    }

    return categoryRepository.findCatalog(ownerId).flatMap(catalog -> Panache.withTransaction(() ->
        Multi.createFrom().iterable(entities)
            .onItem().invoke(entity -> ExpenseCategoryLinkMapper.attachByName(entity.getDetail(), catalog))
            .group().intoLists().of(properties.technical().csv().imports().batchSize())
            .onItem().transformToUniAndConcatenate(expenseRepository::saveImported)
            .collect().last()
            .replaceWithVoid()
    ));
  }
}