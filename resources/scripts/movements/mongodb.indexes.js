(function () {
  const expenses = db.getCollection('expenses');
  if (expenses.findOne({ direction: 'INCOME' }, { _id: 1 })) {
    throw new Error('La colección expenses incluye ingresos del esquema anterior. Usa una base de desarrollo limpia.');
  }

  for (const name of ['expenses', 'incomes']) {
    const movements = db.getCollection(name);
    movements.createIndex(
      { ownerId: 1, date: -1, _id: -1 },
      { name: 'ix_' + name + '_owner_date' },
    );
    movements.createIndex(
      { ownerId: 1, gmailMessageId: 1 },
      {
        name: 'uk_' + name + '_owner_gmail_message',
        unique: true,
        partialFilterExpression: { gmailMessageId: { $type: 'string', $gt: '' } },
      },
    );
  }

  db.getCollection('loans').createIndex(
    { ownerId: 1, date: -1, _id: -1 },
    { name: 'ix_loans_owner_date' },
  );

  db.getCollection('sync_checkpoints').createIndex(
    { ownerId: 1, scope: 1, bankCode: 1 },
    {
      unique: true,
      partialFilterExpression: { bankCode: { $type: 'string' } },
      name: 'uk_sync_checkpoints_owner_scope_bank',
    },
  );

  if (!db.getCollectionNames().includes('gmail_movement_imports')) {
    db.createCollection('gmail_movement_imports');
  }
}());
