db.refresh_tokens.createIndex(
  { tokenHash: 1 },
  { unique: true, name: 'uk_refresh_tokens_hash' },
);

db.refresh_tokens.createIndex(
  { familyId: 1, revokedAt: 1 },
  { name: 'ix_refresh_tokens_family_revoked' },
);

db.refresh_tokens.createIndex(
  { expiresAt: 1 },
  { expireAfterSeconds: 0, name: 'ttl_refresh_tokens_expiration' },
);


db.users.createIndex(
  { googleSub: 1 },
  { unique: true, partialFilterExpression: { googleSub: { $type: 'string' } }, name: 'uk_users_google_sub' },
);

db.users.createIndex(
  { email: 1 },
  { unique: true, partialFilterExpression: { email: { $type: 'string' } }, name: 'uk_users_email' },
);
