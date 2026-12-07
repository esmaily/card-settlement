#!/usr/bin/env bash
set -euo pipefail

# shellcheck disable=SC1091
source "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/java-home.sh"

bash setup.sh
./mvnw -q test

project_dir="$(pwd)"
for case_dir in tests/cases/*; do
  output_dir="$(mktemp -d)"
  trap 'rm -rf "$output_dir"' EXIT
  bash run.sh "$project_dir/$case_dir/feed.json" "$output_dir"
  python3 - "$case_dir/expected.json" "$output_dir/result.json" <<'PY'
import json
import sys

with open(sys.argv[1], encoding="utf-8") as expected_file:
    expected = json.load(expected_file)
with open(sys.argv[2], encoding="utf-8") as actual_file:
    actual = json.load(actual_file)

if actual != expected:
    raise SystemExit(f"Result differs for {sys.argv[1]}")
PY
  rm -rf "$output_dir"
  trap - EXIT
done
