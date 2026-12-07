#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 2 ]]; then
  echo "Usage: bash run.sh /home/jeffry/Documents/dotin/cardSettlement/samples/feed.json /home/jeffry/Documents/dotin/cardSettlement/outdir" >&2
  exit 2
fi

jar_path="target/card-settlement.jar"
if [[ ! -f "$jar_path" ]]; then
  echo "Missing $jar_path. Run 'bash setup.sh' before running the program." >&2
  exit 2
fi

exec java -jar "$jar_path" "$1" "$2"
