package com.homeimprove.backend.service;

import com.homeimprove.backend.model.Contract;
import org.springframework.web.util.HtmlUtils;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Turns a contract into the HTML document DocuSeal renders as a PDF.
 *
 * Every value typed by a user is HTML-escaped, so text like "<b>" or a stray
 * field tag in a description prints as written instead of becoming markup or
 * an extra signing field. The signature and date fields use DocuSeal's HTML
 * field tags, each assigned to one role.
 */
public final class ContractDocument {

    public static final String CONTRACTOR_ROLE = "Contractor";
    public static final String CUSTOMER_ROLE = "Customer";

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.US);

    private ContractDocument() {
    }

    public static String title(Contract contract) {
        return "Home improvement contract: " + contract.getProjectName();
    }

    public static String html(Contract contract) {
        StringBuilder terms = new StringBuilder();
        for (String term : contract.getTerms().lines().toList()) {
            terms.append("<li>").append(escape(term)).append("</li>");
        }

        return """
                <div style="font-family: Georgia, 'Times New Roman', serif; font-size: 12pt; line-height: 1.5; color: #222;">
                  <h1 style="font-size: 20pt; margin: 0 0 4pt;">Home Improvement Contract</h1>
                  <p style="margin: 0 0 18pt; color: #555;">Prepared through TRADE-MON</p>

                  <h2 style="font-size: 13pt; margin: 0 0 6pt;">Parties</h2>
                  <p style="margin: 0 0 4pt;"><strong>Contractor:</strong> %s</p>
                  <p style="margin: 0 0 14pt;"><strong>Customer:</strong> %s</p>

                  <h2 style="font-size: 13pt; margin: 0 0 6pt;">Project</h2>
                  <p style="margin: 0 0 4pt;"><strong>%s</strong></p>
                  <p style="margin: 0 0 14pt; white-space: pre-wrap;">%s</p>

                  <h2 style="font-size: 13pt; margin: 0 0 6pt;">Price and schedule</h2>
                  <p style="margin: 0 0 4pt;"><strong>Total price:</strong> %s (US dollars)</p>
                  <p style="margin: 0 0 4pt;"><strong>Start date:</strong> %s</p>
                  <p style="margin: 0 0 14pt;"><strong>Estimated completion:</strong> %s</p>

                  <h2 style="font-size: 13pt; margin: 0 0 6pt;">Terms</h2>
                  <ol style="margin: 0 0 18pt; padding-left: 18pt;">%s</ol>

                  <p style="margin: 0 0 18pt;">By signing below, both parties agree to the work, price, schedule and terms above.</p>

                  <table style="width: 100%%; border-collapse: collapse;">
                    <tr>
                      <td style="width: 50%%; vertical-align: top; padding-right: 12pt;">
                        <p style="margin: 0 0 4pt;"><strong>Contractor</strong></p>
                        <signature-field name="Contractor signature" role="%s" required="true"
                          style="width: 220px; height: 70px; display: inline-block;"></signature-field>
                        <p style="margin: 4pt 0;">%s</p>
                        <p style="margin: 0;">Date: <date-field name="Contractor date" role="%s" required="true"
                          style="width: 140px; height: 22px; display: inline-block;"></date-field></p>
                      </td>
                      <td style="width: 50%%; vertical-align: top; padding-left: 12pt;">
                        <p style="margin: 0 0 4pt;"><strong>Customer</strong></p>
                        <signature-field name="Customer signature" role="%s" required="true"
                          style="width: 220px; height: 70px; display: inline-block;"></signature-field>
                        <p style="margin: 4pt 0;">%s</p>
                        <p style="margin: 0;">Date: <date-field name="Customer date" role="%s" required="true"
                          style="width: 140px; height: 22px; display: inline-block;"></date-field></p>
                      </td>
                    </tr>
                  </table>
                </div>
                """.formatted(
                escape(contract.getContractorName()),
                escape(contract.getCustomerName()),
                escape(contract.getProjectName()),
                escape(contract.getDescription()),
                money(contract.getCost()),
                contract.getStartDate().format(DATE),
                contract.getEndDate().format(DATE),
                terms,
                CONTRACTOR_ROLE,
                escape(contract.getContractorName()),
                CONTRACTOR_ROLE,
                CUSTOMER_ROLE,
                escape(contract.getCustomerName()),
                CUSTOMER_ROLE);
    }

    private static String money(BigDecimal amount) {
        return NumberFormat.getCurrencyInstance(Locale.US).format(amount);
    }

    private static String escape(String value) {
        return HtmlUtils.htmlEscape(value == null ? "" : value);
    }
}
