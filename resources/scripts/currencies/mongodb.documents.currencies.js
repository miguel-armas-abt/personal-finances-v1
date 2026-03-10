// Idempotent seed. Run mongodb.indexes.js first to enforce one document per ISO code.
(function () {
  const currencies = [
    { code: "PEN", symbol: "S/", name: "Sol peruano", aliases: [], decimalPrecision: 2, enabled: true, default: true },
    { code: "USD", symbol: "$", name: "Dólar estadounidense", aliases: ["US$"], decimalPrecision: 2, enabled: true, default: false }
  ];
  const now = new Date();
  for (const currency of currencies) {
    const { code, ...fields } = currency;
    db.currencies.updateOne(
      { code },
      { $set: { ...fields, updatedAt: now }, $setOnInsert: { createdAt: now } },
      { upsert: true }
    );
  }
})();
