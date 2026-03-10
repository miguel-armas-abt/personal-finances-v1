#!/bin/bash
set -e

source "$(dirname -- "${BASH_SOURCE[0]}")/commons.sh"
select_seed "$@"
JQ="$(resolve_jq)"

print_title "Validate seed JSON ($SEED_NAME)"
print_log "Seed file: $SEED_JSON"
print_log "jq binary: $JQ"

[[ -f "$SEED_JSON" ]] || fail "Seed JSON file does not exist: $SEED_JSON"

if ! "$JQ" -e -s 'length == 1' "$SEED_JSON" >/dev/null 2>&1; then
  fail "Seed file must contain a single valid JSON document: $SEED_JSON"
fi

validate_bank_receipt_templates() {
  if ! "$JQ" -e '
    (.dictionaries | type == "object")
  ' "$SEED_JSON" >/dev/null; then
    fail "Seed JSON must contain an object field: dictionaries"
  fi

  if ! "$JQ" -e '
    (.templates | type == "array")
  ' "$SEED_JSON" >/dev/null; then
    fail "Seed JSON must contain an array field: templates"
  fi

  MISSING_REFS="$("$JQ" -r '
    . as $root
    | [
        $root.templates[]
        | select(.extraction.date.replacementsRef? != null)
        | select($root.dictionaries[.extraction.date.replacementsRef] == null)
        | {
            code: .code,
            replacementsRef: .extraction.date.replacementsRef
          }
      ]
    | .[]
    | "template=" + .code + ", replacementsRef=" + .replacementsRef
  ' "$SEED_JSON")"

  if [[ -n "$MISSING_REFS" ]]; then
    echo -e "${RED}Missing dictionary references:${NC}" >&2
    echo "$MISSING_REFS" >&2
    exit 1
  fi

  DUPLICATED_CODES="$("$JQ" -r '
    .templates
    | group_by(.code)
    | map(select(length > 1))
    | .[]
    | .[0].code
  ' "$SEED_JSON")"

  if [[ -n "$DUPLICATED_CODES" ]]; then
    echo -e "${RED}Duplicated template codes:${NC}" >&2
    echo "$DUPLICATED_CODES" >&2
    exit 1
  fi

  EMPTY_CODES="$("$JQ" -r '
    .templates[]
    | select(.code == null or (.code | tostring | length == 0))
    | @json
  ' "$SEED_JSON")"

  if [[ -n "$EMPTY_CODES" ]]; then
    echo -e "${RED}There are templates without code:${NC}" >&2
    echo "$EMPTY_CODES" >&2
    exit 1
  fi
  if ! "$JQ" -e '.templates | all(.[]; .bankCode | type == "string" and test("^[A-Z][A-Z0-9_]{1,31}$"))' "$SEED_JSON" >/dev/null; then
    fail "Each receipt template requires a valid bankCode."
  fi
  if ! "$JQ" -e '
    .templates | all(.[];
      (if .direction == "EXPENSE" then .bankCode + "_EXPENSES_"
      elif .direction == "INCOME" then .bankCode + "_INCOMES_"
      else null
      end) as $prefix
      | $prefix != null and (.code | startswith($prefix) and length > ($prefix | length))
    )
  ' "$SEED_JSON" >/dev/null; then
    fail "Each receipt template code must start with bankCode and its movement direction."
  fi

}

validate_currencies() {
  if ! "$JQ" -e '
    .currencies
    | type == "array" and length > 0
    and all(.[];
      type == "object"
      and (.code | type == "string" and test("^[A-Z]{3}$"))
      and (.symbol | type == "string" and test("\\S"))
      and (.name | type == "string" and test("\\S"))
      and (.aliases | type == "array" and all(.[]; type == "string" and test("\\S")))
      and (.decimalPrecision | type == "number" and . >= 0 and floor == .)
      and (.enabled | type == "boolean")
      and (.default | type == "boolean")
    )
  ' "$SEED_JSON" >/dev/null; then
    fail "Currencies must be a nonempty array of valid currency documents."
  fi

  if ! "$JQ" -e '.currencies | group_by(.code) | all(.[]; length == 1)' "$SEED_JSON" >/dev/null; then
    fail "Currency codes must be unique."
  fi

  if ! "$JQ" -e '
    [.currencies[] | select(.default)] | length == 1 and .[0].enabled
  ' "$SEED_JSON" >/dev/null; then
    fail "The seed must contain exactly one default currency and it must be enabled."
  fi
}

case "$SEED_NAME" in
  bank-receipt-templates) validate_bank_receipt_templates ;;
  currencies) validate_currencies ;;
esac

echo -e "${CHECK_SYMBOL} Seed JSON is valid"
