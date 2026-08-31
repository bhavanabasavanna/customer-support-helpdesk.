package com.helpdesk.support.lib;

/**
 * Minimal HTML escaping for values (ticket subjects, comment text, names) that are
 * user-controlled but get interpolated directly into email HTML bodies.
 */
public final class HtmlEscape {

    private HtmlEscape() {
    }

    public static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
