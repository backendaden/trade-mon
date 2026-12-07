package com.homeimprove.backend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The only class that talks to DocuSeal (https://www.docuseal.com/docs/api).
 *
 * The API key comes from the DOCUSEAL_API_KEY environment variable and is
 * sent only from here, never to the browser. A test-mode key is free and
 * produces documents marked as test documents, which are not legally binding.
 *
 * Every failure is turned into an IllegalStateException with a message the
 * React pages can show as-is.
 */
@Component
public class DocusealClient {

    /** One person who signs. Either party may sign in any order. */
    public record Signer(String role, String name, String email, String externalId) {
    }

    /** What DocuSeal returns after a contract is sent: its id, and each role's signing URL. */
    public record CreatedSubmission(long id, Map<String, String> signingUrlsByRole) {
    }

    public record SignerStatus(Instant completedAt, Instant declinedAt) {
    }

    public record Document(String name, String url) {
    }

    /** The current state of a sent contract. Document URLs are short-lived, so they are fetched fresh each time. */
    public record SubmissionStatus(String status, Map<String, SignerStatus> signersByRole,
                                   List<Document> documents, String auditLogUrl) {
    }

    private final String apiKey;
    private final RestClient restClient;

    public DocusealClient(@Value("${docuseal.api-key:}") String apiKey,
                          @Value("${docuseal.base-url:https://api.docuseal.com}") String baseUrl) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
    }

    public boolean isConfigured() {
        return !apiKey.isEmpty();
    }

    /**
     * Creates a one-off signing request from HTML. Emails are switched off:
     * both people sign inside TRADE-MON, and either may sign first.
     */
    public CreatedSubmission createSubmission(String name, String html, List<Signer> signers) {
        List<Map<String, Object>> submitters = new ArrayList<>();
        for (Signer signer : signers) {
            Map<String, Object> submitter = new LinkedHashMap<>();
            submitter.put("role", signer.role());
            submitter.put("name", signer.name());
            if (signer.email() != null && !signer.email().isBlank()) {
                submitter.put("email", signer.email());
            }
            submitter.put("external_id", signer.externalId());
            submitter.put("send_email", false);
            submitters.add(submitter);
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("send_email", false);
        // "random" lets either party sign whenever they want, rather than in a fixed order.
        body.put("order", "random");
        body.put("documents", List.of(Map.of("name", name, "html", html)));
        body.put("submitters", submitters);

        Object response = call(() -> restClient.post()
                .uri("/submissions/html")
                .header("X-Auth-Token", requireKey())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(Object.class));

        return readCreated(response);
    }

    public SubmissionStatus getSubmission(long id) {
        Object response = call(() -> restClient.get()
                .uri("/submissions/{id}", id)
                .header("X-Auth-Token", requireKey())
                .retrieve()
                .body(Object.class));

        Map<String, Object> submission = asMap(response);
        Map<String, SignerStatus> signers = new HashMap<>();
        for (Object item : asList(submission.get("submitters"))) {
            Map<String, Object> submitter = asMap(item);
            signers.put(text(submitter.get("role")),
                    new SignerStatus(instant(submitter.get("completed_at")), instant(submitter.get("declined_at"))));
        }

        List<Document> documents = new ArrayList<>();
        for (Object item : asList(submission.get("documents"))) {
            Map<String, Object> document = asMap(item);
            documents.add(new Document(text(document.get("name")), text(document.get("url"))));
        }

        return new SubmissionStatus(text(submission.get("status")), signers, documents,
                text(submission.get("audit_log_url")));
    }

    /*
     * The HTML endpoint returns the submission with its submitters. Older API
     * versions return the list of submitters on its own, each carrying the
     * submission id, so both shapes are accepted.
     */
    private CreatedSubmission readCreated(Object response) {
        List<Object> submitters;
        Long submissionId;
        if (response instanceof List<?> list) {
            submitters = new ArrayList<>(list);
            submissionId = submitters.isEmpty() ? null : number(asMap(submitters.get(0)).get("submission_id"));
        } else {
            Map<String, Object> submission = asMap(response);
            submitters = asList(submission.get("submitters"));
            submissionId = number(submission.get("id"));
        }

        Map<String, String> urls = new HashMap<>();
        for (Object item : submitters) {
            Map<String, Object> submitter = asMap(item);
            urls.put(text(submitter.get("role")), text(submitter.get("embed_src")));
        }
        if (submissionId == null || urls.values().stream().anyMatch(url -> url == null || url.isBlank())) {
            throw new IllegalStateException("DocuSeal did not return signing links for this contract. Try again in a minute.");
        }
        return new CreatedSubmission(submissionId, urls);
    }

    private String requireKey() {
        if (!isConfigured()) {
            throw new IllegalStateException("E-signing is not set up on this server yet. "
                    + "Set the DOCUSEAL_API_KEY environment variable and restart the backend.");
        }
        return apiKey;
    }

    private interface Call {
        Object run();
    }

    private Object call(Call call) {
        try {
            return call.run();
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            if (status == 401 || status == 403) {
                throw new IllegalStateException("DocuSeal did not accept the API key. Check DOCUSEAL_API_KEY and restart the backend.");
            }
            if (status == 404) {
                throw new IllegalStateException("DocuSeal no longer has this contract. It may have been deleted from the DocuSeal dashboard.");
            }
            if (status == 422) {
                throw new IllegalStateException("DocuSeal could not prepare the contract: " + errorText(e)
                        + " Check the contract details and try again.");
            }
            throw new IllegalStateException("DocuSeal had a problem (" + status + "). Try again in a minute.");
        } catch (RestClientException e) {
            throw new IllegalStateException("Could not reach DocuSeal. Check the internet connection and try again.");
        }
    }

    /** DocuSeal sends {"error": "..."} on validation failures. */
    private static String errorText(RestClientResponseException e) {
        String body = e.getResponseBodyAsString();
        int start = body.indexOf("\"error\"");
        if (start >= 0) {
            int open = body.indexOf('"', body.indexOf(':', start) + 1);
            int close = open < 0 ? -1 : body.indexOf('"', open + 1);
            if (open >= 0 && close > open) {
                String message = body.substring(open + 1, close).trim();
                return message.endsWith(".") ? message : message + ".";
            }
        }
        return "it rejected the request.";
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    @SuppressWarnings("unchecked")
    private static List<Object> asList(Object value) {
        return value instanceof List<?> list ? (List<Object>) list : List.of();
    }

    private static String text(Object value) {
        return value == null ? null : value.toString();
    }

    private static Long number(Object value) {
        if (value instanceof Number n) return n.longValue();
        try {
            return value == null ? null : Long.parseLong(value.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Instant instant(Object value) {
        try {
            return value == null ? null : Instant.parse(value.toString());
        } catch (RuntimeException e) {
            return null;
        }
    }
}
