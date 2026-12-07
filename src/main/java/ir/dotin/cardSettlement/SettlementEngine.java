package ir.dotin.cardSettlement;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static ir.dotin.cardSettlement.CardSettlementApplication.AccountInput;
import static ir.dotin.cardSettlement.CardSettlementApplication.AccountSummary;
import static ir.dotin.cardSettlement.CardSettlementApplication.AppliedTransaction;
import static ir.dotin.cardSettlement.CardSettlementApplication.Fees;
import static ir.dotin.cardSettlement.CardSettlementApplication.Feed;
import static ir.dotin.cardSettlement.CardSettlementApplication.RejectedTransaction;
import static ir.dotin.cardSettlement.CardSettlementApplication.SettlementResult;
import static ir.dotin.cardSettlement.CardSettlementApplication.Totals;
import static ir.dotin.cardSettlement.CardSettlementApplication.TransactionInput;

/** Applies the settlement rules in the exact order stated by the challenge. */
final class SettlementEngine {

	SettlementResult settle(Feed feed) {
		Map<String, AccountState> accountsById = new HashMap<>();
		for (AccountInput account : feed.accounts()) {
			accountsById.put(account.accountId(), new AccountState(account.openingBalance()));
		}

		List<TimedTransaction> orderedTransactions = feed.txs().stream()
				.map(tx -> new TimedTransaction(tx, OffsetDateTime.parse(tx.at()).toInstant()))
				.sorted(Comparator.comparing(TimedTransaction::instant)
						.thenComparing(timed -> timed.transaction().txId()))
				.toList();

		Map<String, TransactionInput> firstVersionsById = new HashMap<>();
		Map<String, PurchaseState> appliedPurchasesById = new HashMap<>();
		List<AppliedTransaction> applied = new ArrayList<>();
		List<RejectedTransaction> rejected = new ArrayList<>();
		long totalTopup = 0;
		long totalPurchase = 0;
		long totalRefund = 0;

		for (TimedTransaction timed : orderedTransactions) {
			TransactionInput transaction = timed.transaction();
			TransactionInput firstVersion = firstVersionsById.putIfAbsent(transaction.txId(), transaction);
			if (firstVersion != null) {
				rejected.add(new RejectedTransaction(transaction.txId(),
						sameBusinessFields(firstVersion, transaction) ? "duplicate" : "conflict"));
				continue;
			}

			AccountState account = accountsById.get(transaction.accountId());
			if (account == null) {
				rejected.add(new RejectedTransaction(transaction.txId(), "unknown_account"));
				continue;
			}
			if (transaction.amount() <= 0) {
				rejected.add(new RejectedTransaction(transaction.txId(), "invalid_amount"));
				continue;
			}

			switch (transaction.type()) {
				case "topup" -> {
					account.balance += transaction.amount();
					applied.add(new AppliedTransaction(transaction.txId(), transaction.type(), transaction.amount(), 0));
					totalTopup += transaction.amount();
				}
				case "purchase" -> {
					long fee = calculateFee(transaction.amount(), feed.feeBps(), feed.feeRounding());
					long debit = transaction.amount() + fee;
					if (account.balance < debit) {
						rejected.add(new RejectedTransaction(transaction.txId(), "insufficient_funds"));
						continue;
					}
					account.balance -= debit;
					account.feesPaid += fee;
					appliedPurchasesById.put(transaction.txId(),
							new PurchaseState(transaction.accountId(), transaction.amount(), timed.instant()));
					applied.add(new AppliedTransaction(transaction.txId(), transaction.type(), transaction.amount(), fee));
					totalPurchase += transaction.amount();
				}
				case "refund" -> {
					PurchaseState originalPurchase = appliedPurchasesById.get(transaction.originalTxId());
					if (originalPurchase == null || !originalPurchase.accountId.equals(transaction.accountId())) {
						rejected.add(new RejectedTransaction(transaction.txId(), "unknown_original"));
						continue;
					}
					if (isOutsideRefundWindow(feed.refundWindowDays(), originalPurchase.instant, timed.instant())) {
						rejected.add(new RejectedTransaction(transaction.txId(), "out_of_window"));
						continue;
					}
					long remaining = originalPurchase.amount - originalPurchase.refundedAmount;
					if (transaction.amount() > remaining) {
						rejected.add(new RejectedTransaction(transaction.txId(), "refund_exceeds"));
						continue;
					}
					originalPurchase.refundedAmount += transaction.amount();
					account.balance += transaction.amount();
					applied.add(new AppliedTransaction(transaction.txId(), transaction.type(), transaction.amount(), 0));
					totalRefund += transaction.amount();
				}
				default -> throw new IllegalArgumentException("Unsupported transaction type: " + transaction.type());
			}
		}

		List<AccountSummary> accountSummaries = feed.accounts().stream()
				.sorted(Comparator.comparing(AccountInput::accountId))
				.map(input -> {
					AccountState state = accountsById.get(input.accountId());
					return new AccountSummary(input.accountId(), input.openingBalance(), state.balance, state.feesPaid);
				})
				.toList();
		long collectedFees = accountSummaries.stream().mapToLong(AccountSummary::feesPaid).sum();

		return new SettlementResult(
				accountSummaries,
				new Fees(collectedFees),
				applied,
				rejected,
				new Totals(totalTopup, totalPurchase, totalRefund)
		);
	}

	private boolean sameBusinessFields(TransactionInput first, TransactionInput other) {
		return first.type().equals(other.type())
				&& first.accountId().equals(other.accountId())
				&& first.amount() == other.amount()
				&& Objects.equals(first.originalTxId(), other.originalTxId());
	}

	private long calculateFee(long amount, long feeBps, long feeRounding) {
		long numerator = 2L * amount * feeBps + 10_000L * feeRounding;
		return (numerator / (20_000L * feeRounding)) * feeRounding;
	}

	private boolean isOutsideRefundWindow(Long refundWindowDays, Instant purchaseInstant, Instant refundInstant) {
		if (refundWindowDays == null) {
			return false;
		}
		long elapsedSeconds = refundInstant.getEpochSecond() - purchaseInstant.getEpochSecond();
		long allowedSeconds = refundWindowDays * 86_400L;
		return elapsedSeconds > allowedSeconds;
	}

	private record TimedTransaction(TransactionInput transaction, Instant instant) {
	}

	private static final class AccountState {
		private long balance;
		private long feesPaid;

		private AccountState(long openingBalance) {
			this.balance = openingBalance;
		}
	}

	private static final class PurchaseState {
		private final String accountId;
		private final long amount;
		private final Instant instant;
		private long refundedAmount;

		private PurchaseState(String accountId, long amount, Instant instant) {
			this.accountId = accountId;
			this.amount = amount;
			this.instant = instant;
		}
	}
}
