package ir.dotin.cardSettlement;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Command-line entry point for the card-settlement challenge. */
public final class CardSettlementApplication {

	private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

	private CardSettlementApplication() {
	}

	public static void main(String[] args) throws IOException {
		if (args.length != 2) {
			throw new IllegalArgumentException("Usage: <feed.json> <outdir>");
		}

		Feed feed = OBJECT_MAPPER.readValue(Path.of(args[0]).toFile(), Feed.class);
		SettlementResult result = new SettlementEngine().settle(feed);
		Path outputDirectory = Path.of(args[1]);
		Files.createDirectories(outputDirectory);

		OBJECT_MAPPER.writerWithDefaultPrettyPrinter()
				.writeValue(outputDirectory.resolve("result.json").toFile(), result);
		Files.writeString(
				outputDirectory.resolve("index.html"),
				new HtmlRenderer().render(result, feed.txs().isEmpty()),
				StandardCharsets.UTF_8
		);
	}

	public record Feed(long feeBps, long feeRounding, Long refundWindowDays,
					   List<AccountInput> accounts, List<TransactionInput> txs) {
		public Feed(long feeBps, long feeRounding, List<AccountInput> accounts,
					List<TransactionInput> txs) {
			this(feeBps, feeRounding, null, accounts, txs);
		}
	}

	public record AccountInput(String accountId, long openingBalance) {
	}

	public record TransactionInput(String txId, String type, String accountId, long amount,
						   String at, String originalTxId) {
	}

	public record SettlementResult(List<AccountSummary> accounts, Fees fees,
							   List<AppliedTransaction> applied,
							   List<RejectedTransaction> rejected, Totals totals) {
	}

	public record AccountSummary(String accountId, long openingBalance, long balance, long feesPaid) {
	}

	public record Fees(long collected) {
	}

	public record AppliedTransaction(String txId, String type, long amount, long fee) {
	}

	public record RejectedTransaction(String txId, String reason) {
	}

	public record Totals(long topup, long purchase, long refund) {
	}
}
