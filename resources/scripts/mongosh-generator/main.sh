#!/bin/bash
set -e

source "$(dirname -- "${BASH_SOURCE[0]}")/commons.sh"

: > "$LOG_FILE"
exec > >(tee -a "$LOG_FILE") 2>&1

echo -e "\n########## ${CYAN} MongoDB Seed Generator ${NC}##########\n"

options=(
  "Validate bank receipt templates"
  "Generate bank receipt templates"
  "Validate currencies"
  "Generate currencies"
  "Exit"
)

select option in "${options[@]}"; do
  case $REPLY in
    1) bash "$SCRIPT_DIR/validate-seed-json.sh" bank-receipt-templates || true ;;
    2) bash "$SCRIPT_DIR/generate-mongosh-script.sh" bank-receipt-templates || true ;;
    3) bash "$SCRIPT_DIR/validate-seed-json.sh" currencies || true ;;
    4) bash "$SCRIPT_DIR/generate-mongosh-script.sh" currencies || true ;;
    5) break ;;
    *) echo -e "${RED}Invalid option${NC}" >&2 ;;
  esac
done
