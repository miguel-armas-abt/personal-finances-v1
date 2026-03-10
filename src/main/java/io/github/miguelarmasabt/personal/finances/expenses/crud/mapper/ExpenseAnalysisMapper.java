package io.github.miguelarmasabt.personal.finances.expenses.crud.mapper;

import io.github.miguelarmasabt.personal.finances.expenses.crud.service.ExpenseAnalysisService.CategorySummary;
import io.github.miguelarmasabt.personal.finances.expenses.crud.service.ExpenseAnalysisService.CurrencySummary;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseAnalysis;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseAnalysisCategory;
import io.github.miguelarmasabt.personal.finances.expenses.rest.server.beans.ExpenseAnalysisCurrency;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

@ApplicationScoped
public class ExpenseAnalysisMapper {

  public ExpenseAnalysis toResponse(List<CurrencySummary> currencies) {
    ExpenseAnalysis response = new ExpenseAnalysis();
    response.setCurrencies(currencies.stream().map(this::toCurrency).toList());
    return response;
  }

  private ExpenseAnalysisCurrency toCurrency(CurrencySummary currency) {
    ExpenseAnalysisCurrency response = new ExpenseAnalysisCurrency();
    response.setCurrency(currency.currency());
    response.setTotalAmount(currency.totalAmount().toPlainString());
    response.setCategories(currency.categories().stream().map(this::toCategory).toList());
    return response;
  }

  private ExpenseAnalysisCategory toCategory(CategorySummary category) {
    ExpenseAnalysisCategory response = new ExpenseAnalysisCategory();
    response.setCategoryId(category.categoryId());
    response.setName(category.name());
    response.setAmount(category.amount().toPlainString());
    response.setRatio(category.ratio());
    response.setPercentage(category.percentage());
    return response;
  }
}
