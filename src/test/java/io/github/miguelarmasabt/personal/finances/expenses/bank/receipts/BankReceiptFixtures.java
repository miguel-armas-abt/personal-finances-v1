package io.github.miguelarmasabt.personal.finances.expenses.bank.receipts;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BankReceiptFixtures {

  public static final String CSV_RESOURCE = "/expenses/bank-receipts/gmail-content-searching.csv";

  public static String relativePath(String code) {
    String bank = code.substring(0, code.indexOf('_'));
    return "expenses/bank-receipts/" + bank + "/" + code + ".json";
  }
}
