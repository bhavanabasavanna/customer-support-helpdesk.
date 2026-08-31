package com.helpdesk.support.lib;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;

/**
 * Converts untrusted inbound-email HTML into plain text. Used exclusively for inbound mail:
 * ticket descriptions and comments created from an email must never contain live HTML, since
 * they're stored as plain TEXT columns and rendered as plain text in the frontend (no
 * dangerouslySetInnerHTML anywhere) - converting to text at ingestion is what makes that
 * rendering safe, rather than relying on every future reader to escape correctly.
 *
 * Uses jsoup's tree parser (not regex) specifically because regex-based tag stripping is
 * unreliable against malformed/obfuscated HTML (e.g. nested or broken tags) - a real parser
 * handles that correctly and strips 100% of markup, including <script>/<style> contents.
 */
public final class HtmlToPlainText {

    private static final int MAX_LENGTH = 50_000;

    private HtmlToPlainText() {
    }

    public static String convert(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        // Safelist.none() strips every tag, including script/style and their text content is
        // dropped for script/style specifically because jsoup treats them as non-text nodes;
        // Jsoup.clean would keep other tags' inner text, so cleaning first then parsing text
        // out of the result guarantees no markup survives even if clean() leaves entities.
        String cleaned = Jsoup.clean(html, Safelist.none());
        Document doc = Jsoup.parse(cleaned);
        doc.outputSettings().prettyPrint(false);
        String text = doc.text();
        return truncate(text.strip());
    }

    private static String truncate(String text) {
        if (text.length() <= MAX_LENGTH) {
            return text;
        }
        return text.substring(0, MAX_LENGTH) + "\n\n[Message truncated - original was longer]";
    }
}
