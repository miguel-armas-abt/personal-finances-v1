db.expense_categories.createIndex({ownerId: 1, name: 1}, {unique: true});
db.expense_categories.createIndex({ownerId: 1, _id: 1});
db.expenses.createIndex({ownerId: 1, "detail.categoryId": 1});
db.expenses.createIndex({ownerId: 1, "detail.categoryId": 1, date: 1});
db.sync_checkpoints.createIndex({ownerId: 1, scope: 1});
