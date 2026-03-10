db.currencies.createIndex({ code: 1 }, { unique: true, name: "uk_currencies_code" });
db.currencies.createIndex(
  { default: 1 },
  {
    unique: true,
    partialFilterExpression: { default: true },
    name: "uk_currencies_single_default"
  }
);
