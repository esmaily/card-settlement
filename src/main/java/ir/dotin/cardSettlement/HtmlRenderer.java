package ir.dotin.cardSettlement;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static ir.dotin.cardSettlement.CardSettlementApplication.AccountSummary;
import static ir.dotin.cardSettlement.CardSettlementApplication.RejectedTransaction;
import static ir.dotin.cardSettlement.CardSettlementApplication.SettlementResult;

/** Builds a self-contained report that can be opened directly from file://. */
final class HtmlRenderer {

	private static final Map<String, String> REASON_LABELS = Map.of(
			"duplicate", "تکراری",
			"conflict", "تعارض شناسه",
			"unknown_account", "حساب ناشناس",
			"invalid_amount", "مبلغ نامعتبر",
			"insufficient_funds", "موجودی ناکافی",
			"unknown_original", "خرید مرجع نامعتبر",
			"refund_exceeds", "بیشتر از مانده خرید",
			"out_of_window", "خارج از مهلت"
	);

	String render(SettlementResult result, boolean inputWasEmpty) {
		StringBuilder html = new StringBuilder();
		html.append("<!doctype html><html lang=\"fa\" dir=\"rtl\"><head><meta charset=\"utf-8\">")
				.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
				.append("<title>گزارش تسویه کارت</title><style>")
				.append("body{font-family:Tahoma,Arial,sans-serif;background:#f5f7fb;color:#172033;margin:0}")
				.append("main{max-width:1000px;margin:32px auto;padding:0 20px}section{background:#fff;border-radius:12px;padding:20px;margin:16px 0;box-shadow:0 2px 12px #17203312}")
				.append(".metrics{display:grid;grid-template-columns:repeat(auto-fit,minmax(150px,1fr));gap:12px}.metric{background:#edf4ff;border-radius:8px;padding:12px}.metric b{display:block;font-size:22px;margin-top:6px}")
				.append("table{width:100%;border-collapse:collapse}th,td{padding:10px;border-bottom:1px solid #e4e8ef;text-align:right}ul{padding-right:22px}li{margin:8px 0}.empty{font-weight:bold;color:#52657d}</style></head><body><main>")
				.append("<h1>گزارش تسویه کارت</h1><section><h2>خلاصه</h2><div class=\"metrics\">");

		metric(html, "کارمزد جمع‌شده", "fees.collected", result.fees().collected());
		metric(html, "جمع شارژ", "totals.topup", result.totals().topup());
		metric(html, "جمع خرید", "totals.purchase", result.totals().purchase());
		metric(html, "جمع استرداد", "totals.refund", result.totals().refund());
		metric(html, "تعداد ردشده", "rejected.count", result.rejected().size());
		html.append("</div></section>");

		if (inputWasEmpty) {
			html.append("<section><p class=\"empty\" data-k=\"empty\">داده‌ای نیست</p></section>");
		}

		html.append("<section><h2>حساب‌ها</h2><table><thead><tr><th>حساب</th><th>موجودی اول</th><th>تغییر خالص</th><th>موجودی نهایی</th><th>کارمزد پرداختی</th></tr></thead><tbody>");
		for (AccountSummary account : result.accounts()) {
			html.append("<tr data-account=\"").append(escape(account.accountId())).append("\"><td>")
					.append(escape(account.accountId())).append("</td><td>").append(account.openingBalance())
					.append("</td><td>").append(account.balance() - account.openingBalance())
					.append("</td><td>").append(account.balance()).append("</td><td>").append(account.feesPaid())
					.append("</td></tr>");
		}
		html.append("</tbody></table></section>");

		appendRejections(html, result.rejected());
		html.append("</main></body></html>");
		return html.toString();
	}

	private void appendRejections(StringBuilder html, List<RejectedTransaction> rejected) {
		html.append("<section><h2>تراکنش‌های ردشده</h2>");
		if (rejected.isEmpty()) {
			html.append("<p>تراکنش ردشده‌ای وجود ندارد.</p>");
		} else {
			html.append("<ul>");
			for (RejectedTransaction transaction : rejected) {
				html.append("<li><code>").append(escape(transaction.txId())).append("</code>: ")
						.append(REASON_LABELS.get(transaction.reason())).append("</li>");
			}
			html.append("</ul>");
		}

		Map<String, Long> counts = new LinkedHashMap<>();
		for (RejectedTransaction transaction : rejected) {
			counts.merge(transaction.reason(), 1L, Long::sum);
		}
		for (Map.Entry<String, Long> entry : counts.entrySet()) {
			html.append("<span data-k=\"reason.").append(entry.getKey()).append("\" data-v=\"")
					.append(entry.getValue()).append("\">").append(entry.getValue()).append("</span>");
		}
		html.append("</section>");
	}

	private void metric(StringBuilder html, String label, String key, long value) {
		html.append("<div class=\"metric\" data-k=\"").append(key).append("\" data-v=\"")
				.append(value).append("\"><span>").append(label).append("</span><b>").append(value).append("</b></div>");
	}

	private String escape(String value) {
		return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
				.replace("\"", "&quot;");
	}
}
