package com.helpdesk.support.lib;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HtmlToPlainTextTest {

    @Test
    void stripsScriptAndStyleContentEntirely() {
        String html = "<html><head><style>body{color:red}</style></head>"
                + "<body><script>alert('xss')</script><p>Hello <b>world</b></p></body></html>";

        String result = HtmlToPlainText.convert(html);

        assertThat(result).isEqualTo("Hello world");
        assertThat(result).doesNotContain("alert", "color:red", "<", ">");
    }

    @Test
    void handlesMalformedUnclosedTags_withoutLeakingMarkup() {
        String html = "<div>Unclosed <b>bold and <i>italic text";

        String result = HtmlToPlainText.convert(html);

        assertThat(result).isEqualTo("Unclosed bold and italic text");
        assertThat(result).doesNotContain("<", ">");
    }

    @Test
    void obfuscatedScriptAttempt_isNeutralized() {
        String html = "<img src=x onerror=\"alert(1)\">Caption text";

        String result = HtmlToPlainText.convert(html);

        assertThat(result).doesNotContain("onerror", "alert", "<img");
        assertThat(result).contains("Caption text");
    }

    @Test
    void plainTextInput_isUnaffected() {
        assertThat(HtmlToPlainText.convert("Just plain text, no markup.")).isEqualTo("Just plain text, no markup.");
    }

    @Test
    void blankOrNullInput_returnsEmptyString() {
        assertThat(HtmlToPlainText.convert(null)).isEmpty();
        assertThat(HtmlToPlainText.convert("   ")).isEmpty();
    }
}
