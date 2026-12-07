package ir.dotin.cardSettlement;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CardSettlementApplicationTests {

	@Test
	void roundsHalfUpAndAcceptsAnExactBalance() {
		var result = settle(150, 100,
				List.of(account("A", 152_300)),
				List.of(transaction("P-1", "purchase", "A", 150_000, "2026-01-01T09:00:00+03:30", null)));

		assertEquals(0, result.accounts().getFirst().balance());
		assertEquals(2_300, result.accounts().getFirst().feesPaid());
		assertEquals(2_300, result.applied().getFirst().fee());
	}

	@Test
	void treatsARepeatOfARejectedOriginalAsDuplicate() {
		var result = settle(0, 1,
				List.of(account("A", 0)),
				List.of(
						transaction("P-1", "purchase", "A", 10, "2026-01-01T09:00:00Z", null),
						transaction("T-1", "topup", "A", 20, "2026-01-01T10:00:00Z", null),
						transaction("P-1", "purchase", "A", 10, "2026-01-01T11:00:00Z", null)
				));

		assertEquals(List.of("insufficient_funds", "duplicate"),
				result.rejected().stream().map(CardSettlementApplication.RejectedTransaction::reason).toList());
		assertEquals(20, result.accounts().getFirst().balance());
	}

	@Test
	void usesOrdinalTxIdOrderForSimultaneousTransactions() {
		var result = settle(0, 1,
				List.of(account("A", 0)),
				List.of(
						transaction("E-9", "topup", "A", 200, "2026-04-02T09:00:00+03:30", null),
						transaction("E-10", "purchase", "A", 100, "2026-04-02T05:30:00Z", null)
				));

		assertEquals("E-10", result.rejected().getFirst().txId());
		assertEquals("insufficient_funds", result.rejected().getFirst().reason());
		assertEquals(200, result.accounts().getFirst().balance());
	}

	@Test
	void refundsOnlyAppliedAmountsAndNeverReturnsFees() {
		var result = settle(0, 1,
				List.of(account("A", 500)),
				List.of(
						transaction("P-1", "purchase", "A", 500, "2026-01-01T09:00:00Z", null),
						transaction("R-1", "refund", "A", 600, "2026-01-01T10:00:00Z", "P-1"),
						transaction("R-2", "refund", "A", 300, "2026-01-01T11:00:00Z", "P-1"),
						transaction("R-3", "refund", "A", 200, "2026-01-01T12:00:00Z", "P-1")
				));

		assertEquals(500, result.accounts().getFirst().balance());
		assertEquals(List.of("refund_exceeds"),
				result.rejected().stream().map(CardSettlementApplication.RejectedTransaction::reason).toList());
		assertEquals(500, result.totals().refund());
	}

	@Test
	void checksTheRefundWindowBeforeTheRefundLimit() {
		var result = new SettlementEngine().settle(new CardSettlementApplication.Feed(
				0, 1, 1L,
				List.of(account("A", 500)),
				List.of(
						transaction("P-1", "purchase", "A", 500, "2026-06-01T12:15:00Z", null),
						transaction("R-EXACT", "refund", "A", 100, "2026-06-02T15:45:00+03:30", "P-1"),
						transaction("R-LATE", "refund", "A", 500, "2026-06-03T12:15:01Z", "P-1")
				)));

		assertEquals(100, result.totals().refund());
		assertEquals("out_of_window", result.rejected().getFirst().reason());
	}

	private CardSettlementApplication.SettlementResult settle(long feeBps, long feeRounding,
			List<CardSettlementApplication.AccountInput> accounts,
			List<CardSettlementApplication.TransactionInput> transactions) {
		return new SettlementEngine().settle(new CardSettlementApplication.Feed(feeBps, feeRounding, accounts, transactions));
	}

	private CardSettlementApplication.AccountInput account(String id, long openingBalance) {
		return new CardSettlementApplication.AccountInput(id, openingBalance);
	}

	private CardSettlementApplication.TransactionInput transaction(String id, String type, String accountId,
			long amount, String at, String originalTxId) {
		return new CardSettlementApplication.TransactionInput(id, type, accountId, amount, at, originalTxId);
	}
}
