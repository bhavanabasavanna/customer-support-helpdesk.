package com.helpdesk.support.service;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Deterministic (non-LLM) fallback implementation of {@link EmailSummaryService}. No AI/LLM
 * integration exists anywhere in this codebase (confirmed by inspection - no SDK dependency, no
 * API client, no prompt anywhere), and the product explicitly asked not to silently introduce a
 * paid external AI API - so this is the only summarizer today, not a stopgap bolted on alongside
 * a real one.
 *
 * <p>This is deliberately an EXTRACTIVE cleaner, not an abstractive summarizer: it never rewrites
 * or paraphrases the customer's own sentences, it only removes boilerplate - quoted history,
 * signatures, disclaimers/footers, tracking links - and truncates. That is what makes "do not
 * change customer meaning" and "do not invent missing information" true by construction rather
 * than by careful prompting. A future LLM-backed {@link EmailSummaryService} could produce a more
 * polished, genuinely-rewritten summary (e.g. the exact prose style in the product's example) -
 * this fallback approximates it structurally instead, and can be swapped in later behind the same
 * interface with zero changes to {@code EmailToTicketService} or {@code TicketService}.
 */
@Service
public class DeterministicEmailSummaryService implements EmailSummaryService {

    // A line matching one of these means "the quoted/forwarded history starts here" - everything
    // from that line to the end of the email is discarded.
    private static final List<Pattern> QUOTE_START_PATTERNS = List.of(
            Pattern.compile("^>.*"),
            Pattern.compile("(?i)^on .{0,80}wrote:\\s*$"),
            Pattern.compile("(?i)^-{2,}\\s*original message\\s*-{2,}$"),
            Pattern.compile("(?i)^-{2,}\\s*forwarded message\\s*-{2,}$"),
            Pattern.compile("(?i)^from:\\s*.+$"),
            Pattern.compile("(?i)^sent:\\s*.+$")
    );

    // The RFC 3676 signature delimiter - a line that is exactly "--" always starts a signature.
    private static final Pattern SIGNATURE_DELIMITER = Pattern.compile("^--\\s*$");

    // Closing valedictions only count as a signature start near the END of the message (see
    // isNearEnd) - "Thanks for the help, but the issue is still happening" mid-email must not
    // truncate real content just because it starts with "Thanks".
    private static final Pattern CLOSING_PHRASE = Pattern.compile(
            "(?i)^(regards|best regards|kind regards|warm regards|best|thanks|thank you|sincerely|cheers)[,.]?\\s*$");

    private static final Pattern FOOTER_KEYWORDS = Pattern.compile(
            "(?i).*(unsubscribe|this email and any attachments|confidential|view (this|it) in your browser|"
                    + "you are receiving this (email|message) because|privacy policy|terms of service).*");

    private static final Pattern URL_PATTERN = Pattern.compile("https?://\\S+");

    private static final int MAX_SUMMARY_CHARS = 700;
    private static final int MAX_SENTENCES = 6;

    @Override
    public String summarize(String subject, String rawBody) {
        String body = rawBody == null ? "" : rawBody;

        String cleaned = collapseWhitespace(stripUrls(String.join("\n", extractLeadingContent(body))));
        String truncated = limitToSentences(cleaned);
        if (!truncated.isBlank()) {
            return truncated;
        }

        // Degenerate case: the entire email was boilerplate (all quote/signature/footer, no real
        // content left). Never return an empty description, and never fabricate text that wasn't
        // in the original - fall back to the email's first non-empty line instead.
        String fallback = limitToSentences(collapseWhitespace(stripUrls(firstNonEmptyLine(body))));
        return fallback.isBlank() ? "(no message content)" : fallback;
    }

    private List<String> extractLeadingContent(String body) {
        String[] lines = body.replace("\r\n", "\n").split("\n", -1);
        List<String> kept = new ArrayList<>();
        int total = lines.length;
        for (int i = 0; i < total; i++) {
            String trimmed = lines[i].strip();
            if (isQuoteStart(trimmed) || SIGNATURE_DELIMITER.matcher(trimmed).matches()) {
                break;
            }
            if (CLOSING_PHRASE.matcher(trimmed).matches() && isNearEnd(i, total)) {
                break;
            }
            if (FOOTER_KEYWORDS.matcher(trimmed).matches()) {
                break;
            }
            kept.add(lines[i]);
        }
        return kept;
    }

    private boolean isQuoteStart(String line) {
        if (line.isEmpty()) {
            return false;
        }
        for (Pattern p : QUOTE_START_PATTERNS) {
            if (p.matcher(line).matches()) {
                return true;
            }
        }
        return false;
    }

    private boolean isNearEnd(int index, int total) {
        if (total <= 1) {
            return true;
        }
        return index >= total - 6 || index >= total * 0.7;
    }

    private String firstNonEmptyLine(String body) {
        for (String line : body.replace("\r\n", "\n").split("\n")) {
            if (!line.isBlank()) {
                return line.strip();
            }
        }
        return "";
    }

    private String stripUrls(String text) {
        return URL_PATTERN.matcher(text).replaceAll("").trim();
    }

    private String collapseWhitespace(String text) {
        String collapsedBlankLines = text.replaceAll("\n{3,}", "\n\n");
        return collapsedBlankLines.replaceAll("[ \\t]{2,}", " ").strip();
    }

    private String limitToSentences(String text) {
        if (text.isBlank()) {
            return "";
        }
        String[] sentences = text.split("(?<=[.!?])\\s+");
        StringBuilder result = new StringBuilder();
        int count = 0;
        for (String sentence : sentences) {
            if (count >= MAX_SENTENCES) {
                break;
            }
            if (!result.isEmpty() && result.length() + sentence.length() + 1 > MAX_SUMMARY_CHARS) {
                break;
            }
            if (!result.isEmpty()) {
                result.append(' ');
            }
            result.append(sentence);
            count++;
        }
        String out = result.toString().strip();
        if (!out.isEmpty()) {
            return out;
        }
        // No sentence-ending punctuation anywhere (e.g. one long unpunctuated line) - hard-wrap
        // on a word boundary instead of returning nothing.
        if (text.length() <= MAX_SUMMARY_CHARS) {
            return text;
        }
        int cut = text.lastIndexOf(' ', MAX_SUMMARY_CHARS);
        return (cut > 0 ? text.substring(0, cut) : text.substring(0, MAX_SUMMARY_CHARS)).strip();
    }
}
