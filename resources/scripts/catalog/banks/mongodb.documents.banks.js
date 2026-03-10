(function () {
  const banks = [
    { _id: "BBVA", name: "BBVA" },
    { _id: "BCP", name: "BCP" },
    { _id: "IBK", name: "Interbank" },
    { _id: "EFECTIVA", name: "Financiera Efectiva" }
  ];

  db.getCollection("banks").bulkWrite(banks.map(({ _id, name }) => ({
    updateOne: {
      filter: { _id },
      update: { $set: { name }, $setOnInsert: { enabled: true } },
      upsert: true
    }
  })));
}());
