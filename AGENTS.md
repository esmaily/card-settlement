# Card Settlement Agent Guide

Build the deliverable with `bash setup.sh`. Run it with
`bash run.sh /abs/path/feed.json /abs/path/outdir`; the command must produce
`result.json` and `index.html` in the supplied output directory.

Use `long` for every monetary value and fee calculation. Sort by actual instant
from the offset timestamp, then use Java's ordinal `String.compareTo` behaviour
for `txId`. Register the first version of every `txId` before applying any
validation; later versions are only `duplicate` or `conflict`. Preserve the
challenge's rejection order, and never mutate balances, fees, totals, or refund
allowance for a rejected transaction.
When `refundWindowDays` exists, check `out_of_window` after a valid original
purchase and before `refund_exceeds`; an interval exactly equal to the window
is valid.

After every code change run `bash test.sh`. Before packaging, run
`python3 selfcheck.py` after adding the real `TEAM.txt`; it validates the
submission layout and all supplied fixtures.
