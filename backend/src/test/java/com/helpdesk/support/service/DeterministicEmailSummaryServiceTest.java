package com.helpdesk.support.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DeterministicEmailSummaryServiceTest {

    private final DeterministicEmailSummaryService service = new DeterministicEmailSummaryService();

    @Test
    void plainShortEmail_isReturnedEssentiallyUnchanged() {
        String summary = service.summarize("Invoice upload is failing",
                "Hi Support Team, we are unable to upload invoice BILL/2026-27/08/01821 since yesterday.");

        assertThat(summary).contains("BILL/2026-27/08/01821");
        assertThat(summary).contains("unable to upload invoice");
    }

    @Test
    void quotedReplyHistory_isRemoved() {
        String body = """
                We tried again this morning and it still fails.

                On Mon, Jan 5, 2026 at 3:00 PM Support <support@example.com> wrote:
                > Can you confirm which browser you used?
                > Thanks, Support Team""";

        String summary = service.summarize("Invoice upload failing", body);

        assertThat(summary).contains("We tried again this morning");
        assertThat(summary).doesNotContain("Can you confirm");
        assertThat(summary).doesNotContain("wrote:");
    }

    @Test
    void outlookStyleForwardHeader_isRemoved() {
        String body = """
                The issue is still happening on our end.

                -----Original Message-----
                From: Someone Else
                Sent: Monday
                Subject: FW: old thread
                Old unrelated content here.""";

        String summary = service.summarize("Subject", body);

        assertThat(summary).contains("The issue is still happening");
        assertThat(summary).doesNotContain("Old unrelated content");
    }

    @Test
    void emailSignature_isRemoved() {
        String body = """
                Please look into this as soon as possible, it's blocking our billing run.

                Regards,
                Jane Doe
                Finance Manager, ABC Corp
                Phone: 555-0100""";

        String summary = service.summarize("Subject", body);

        assertThat(summary).contains("blocking our billing run");
        assertThat(summary).doesNotContain("Finance Manager");
        assertThat(summary).doesNotContain("555-0100");
    }

    @Test
    void midEmailClosingWord_isNotMistakenForASignature() {
        String body = "Thanks for looking into this, but the error is still occurring after the fix you suggested "
                + "yesterday, and we need this resolved urgently.";

        String summary = service.summarize("Subject", body);

        assertThat(summary).contains("still occurring");
    }

    @Test
    void disclaimerAndUnsubscribeFooter_isRemoved() {
        String body = """
                The export feature times out every time for our account.

                This email and any attachments are confidential and intended solely for the addressee.
                Click here to unsubscribe from these notifications.""";

        String summary = service.summarize("Subject", body);

        assertThat(summary).contains("export feature times out");
        assertThat(summary).doesNotContain("confidential");
        assertThat(summary).doesNotContain("unsubscribe");
    }

    @Test
    void trackingUrls_areStripped() {
        String body = "The dashboard link is broken: https://track.example.com/click?id=abc123&campaign=xyz please fix.";

        String summary = service.summarize("Subject", body);

        assertThat(summary).doesNotContain("https://");
    }

    @Test
    void excessiveWhitespace_isCollapsed() {
        String body = "There   is   a   problem\n\n\n\n\nwith the export.";

        String summary = service.summarize("Subject", body);

        assertThat(summary).doesNotContain("   ");
        assertThat(summary).doesNotContain("\n\n\n");
    }

    @Test
    void veryLongEmail_isTruncatedToASafeLength() {
        StringBuilder body = new StringBuilder();
        for (int i = 0; i < 50; i++) {
            body.append("This is sentence number ").append(i).append(" describing the issue in detail. ");
        }

        String summary = service.summarize("Subject", body.toString());

        assertThat(summary.length()).isLessThanOrEqualTo(750);
    }

    @Test
    void emailThatIsEntirelyBoilerplate_stillProducesANonEmptyDescription() {
        String body = """
                --
                Jane Doe
                Sent from my iPhone""";

        String summary = service.summarize("Subject", body);

        assertThat(summary).isNotBlank();
    }

    @Test
    void nullOrBlankBody_stillProducesANonNullDescription() {
        assertThat(service.summarize("Subject", "")).isNotBlank();
        assertThat(service.summarize("Subject", null)).isNotBlank();
    }

    @Test
    void neverFabricatesContentNotPresentInTheOriginal() {
        String body = "The upload button does nothing when clicked.";

        String summary = service.summarize("Subject", body);

        // Every word in the summary must have come from the original body - this is an
        // extractive cleaner, never a rewrite.
        for (String word : summary.replaceAll("[^a-zA-Z ]", "").split(" ")) {
            if (!word.isBlank()) {
                assertThat(body.toLowerCase()).contains(word.toLowerCase());
            }
        }
    }
}
