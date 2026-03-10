#!/bin/bash
set -e

source "$(dirname -- "${BASH_SOURCE[0]}")/commons.sh"
select_seed "$@"
JQ="$(resolve_jq)"

print_title "Generate mongosh script ($SEED_NAME)"
bash "$SCRIPT_DIR/validate-seed-json.sh" "$SEED_NAME"

generate_bank_receipt_templates() {
  local dictionaries_json
  dictionaries_json="$("$JQ" -c '.dictionaries' "$SEED_JSON")"
  local templates_json
  templates_json="$("$JQ" -c '.templates' "$SEED_JSON")"

  cat > "$OUTPUT_FILE" <<EOF
(function () {
  const COLLECTION_NAME = "bank_receipt_templates";

  const DICTIONARIES = $dictionaries_json;

  const templates = $templates_json;

  const collection = db.getCollection(COLLECTION_NAME);

  function resolveDictionaryReferences(template) {
    if (!template.extraction || !template.extraction.date) {
      return template;
    }

    const date = template.extraction.date;
    const ref = date.replacementsRef;

    if (!ref) {
      return template;
    }

    const dictionary = DICTIONARIES[ref];

    if (!dictionary) {
      throw new Error("Dictionary not found: " + ref + " for template: " + template.code);
    }

    date.replacements = dictionary;
    delete date.replacementsRef;

    return template;
  }

  templates
    .map(resolveDictionaryReferences)
    .forEach((template) => {
      template.updatedAt = new Date();

      collection.updateOne(
        { code: template.code },
        {
          \$set: template,
          \$setOnInsert: {
            createdAt: new Date()
          }
        },
        { upsert: true }
      );

      print("Upserted bank receipt template: " + template.code);
    });

  print("Bank receipt templates were generated successfully.");
}());
EOF
}

generate_currencies() {
  local currencies_json
  currencies_json="$("$JQ" -c '.currencies' "$SEED_JSON")"

  cat > "$OUTPUT_FILE" <<EOF
// Idempotent seed. Run mongodb.indexes.js first to enforce one document per ISO code.
(function () {
  const currencies = $currencies_json;
  const now = new Date();
  for (const currency of currencies) {
    const { code, ...fields } = currency;
    db.currencies.updateOne(
      { code },
      { \$set: { ...fields, updatedAt: now }, \$setOnInsert: { createdAt: now } },
      { upsert: true }
    );
  }
})();
EOF
}

case "$SEED_NAME" in
  bank-receipt-templates) generate_bank_receipt_templates ;;
  currencies) generate_currencies ;;
esac

echo -e "${CHECK_SYMBOL} Generated: $OUTPUT_FILE"
