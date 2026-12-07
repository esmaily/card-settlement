# Card Settlement Agent Guide

## Goal and execution contract

Implement the complete card-settlement challenge described in
`Challenge-CardSettlement.md`. Build with `bash setup.sh`; run with
`bash run.sh /abs/path/feed.json /abs/path/outdir`. Each run must exit zero and
create only `result.json` and `index.html` in the supplied output directory.
Do not require network access, compilation, Maven, or writes to the project
directory at runtime. Use `java -jar target/card-settlement.jar` from `run.sh`.

## Settlement rules

- Use `long` for every money value, total, and fee calculation. Never use
  `float`, `double`, `BigDecimal` rounding, or locale-sensitive formatting.
- Parse `at` as an offset timestamp and sort by the actual `Instant`, then by
  Java `String.compareTo` on `txId`. The input order and host timezone must not
  affect the result.
- Register the first processed version of each `txId` before any validation.
  Every later version compares only with that first version: equal business
  fields (`type`, `accountId`, `amount`, `originalTxId`) mean `duplicate`; any
  difference means `conflict`.
- Preserve rejection precedence exactly: duplicate/conflict, unknown account,
  invalid amount, then type-specific checks. A rejected row changes no state.
- Calculate a purchase fee with integer arithmetic only:
  `((2 * amount * feeBps + 10000 * feeRounding) / (20000 * feeRounding)) * feeRounding`.
  Exact half values round up.
- A refund requires an earlier, applied purchase on the same account. It may
  refund only the remaining purchase amount; purchase fees are never refunded.
- If `refundWindowDays` is present, check `out_of_window` after a valid
  original purchase and before `refund_exceeds`. Compare elapsed seconds;
  exactly `refundWindowDays * 86400` seconds is allowed.

## Output and HTML

- `result.json` must contain exactly `accounts`, `fees`, `applied`, `rejected`,
  and `totals`. Emit JSON integers, preserve processing-array order, and sort
  account summaries by ordinal `accountId`.
- Generate a self-contained `index.html` with no external resources. Include
  the required `data-k`, integer `data-v`, account `data-account` rows,
  visible rejected transaction IDs with the exact Persian reason labels, and a
  visible `data-k="empty"` message when `txs` is empty.

## Verification and submission

After every code change run `bash test.sh`. Before packaging, run
`bash setup.sh` and `python3 selfcheck.py`; it must report no errors. Keep 3 to
20 manually verified cases under `tests/cases`. Keep `TEAM.txt` with the real
team phone numbers, and create the final archive only with
`python3 selfcheck.py --zip <leader-mobile>`.
