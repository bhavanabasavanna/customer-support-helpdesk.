package com.helpdesk.support.inboundemail;

import com.helpdesk.support.config.AttachmentProperties;
import com.helpdesk.support.config.GmailProperties;
import com.helpdesk.support.google.GmailAuthenticator;
import com.helpdesk.support.service.MailPollStateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Verifies GmailInboundEmailService's request construction and JSON-shape parsing against
 * realistic Gmail API payloads, using MockRestServiceServer to simulate Gmail's HTTP API.
 *
 * This is MOCKED verification only. No real Gmail account, OAuth client, or refresh token is
 * involved anywhere in this test - it proves the parsing/mapping/screening/loop-protection logic
 * is correct against the documented Gmail JSON shape, not that a real Gmail mailbox would behave
 * identically. See docs/gmail-email-setup.md for what a genuine live-Gmail test would additionally
 * require.
 */
class GmailInboundEmailServiceTest {

    private static final String BASE = "https://gmail.googleapis.com/gmail/v1/users/me";

    // Before every fixture's internalDate (1735689600000 = 2025-01-01T00:00:00Z), so a checkpoint
    // already sitting here means "this message is new" for every parsing/mapping test below -
    // those tests are about parsing, not about the baseline/checkpoint feature itself.
    private static final Instant CHECKPOINT_BEFORE_FIXTURES = Instant.parse("2024-01-01T00:00:00Z");

    private AttachmentProperties attachmentProperties;
    private GmailAuthenticator authenticator;
    private MailPollStateService mailPollStateService;
    private MockRestServiceServer server;
    private GmailInboundEmailService service;

    @BeforeEach
    void setUp() {
        GmailProperties properties = new GmailProperties();
        properties.setClientId("client");
        properties.setClientSecret("secret");
        properties.setRefreshToken("refresh");
        properties.setSupportMailbox("support@example.com");

        authenticator = mock(GmailAuthenticator.class);
        when(authenticator.isConfigured()).thenReturn(true);
        when(authenticator.acquireAccessToken()).thenReturn("fake-token");

        attachmentProperties = new AttachmentProperties();

        mailPollStateService = mock(MailPollStateService.class);
        when(mailPollStateService.getCheckpoint(eq("GMAIL"), eq("support@example.com")))
                .thenReturn(Optional.of(CHECKPOINT_BEFORE_FIXTURES));

        RestClient.Builder restClientBuilder = RestClient.builder();
        server = MockRestServiceServer.bindTo(restClientBuilder).build();

        service = new GmailInboundEmailService(properties, authenticator, attachmentProperties, restClientBuilder,
                mailPollStateService);
    }

    private String base64Url(String text) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void fetchNewMessages_parsesHtmlBodyIntoSafePlainText() {
        String listBody = """
                { "messages": [ { "id": "gmail-msg-1", "threadId": "thread-1" } ] }
                """;
        String fullBody = """
                {
                  "id": "gmail-msg-1",
                  "threadId": "thread-1",
                  "internalDate": "1735689600000",
                  "payload": {
                    "mimeType": "text/html",
                    "headers": [
                      { "name": "From", "value": "Jane Doe <JANE@example.com>" },
                      { "name": "Subject", "value": "Payment failed" },
                      { "name": "Message-ID", "value": "<abc@mail.example.com>" }
                    ],
                    "body": { "data": "%s" }
                  }
                }
                """.formatted(base64Url("<p>My <b>card</b> was declined.</p><script>evil()</script>"));

        server.expect(requestTo(containsString(BASE + "/messages?q=")))
                .andExpect(method(GET))
                .andExpect(header("Authorization", "Bearer fake-token"))
                .andRespond(withSuccess(listBody, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/messages/gmail-msg-1?format=full")))
                .andRespond(withSuccess(fullBody, MediaType.APPLICATION_JSON));

        List<InboundEmailMessage> messages = service.fetchNewMessages();

        assertThat(messages).hasSize(1);
        InboundEmailMessage message = messages.get(0);
        assertThat(message.providerMessageId()).isEqualTo("gmail-msg-1");
        assertThat(message.internetMessageId()).isEqualTo("<abc@mail.example.com>");
        assertThat(message.conversationId()).isEqualTo("thread-1");
        assertThat(message.fromEmail()).isEqualTo("jane@example.com");
        assertThat(message.fromName()).isEqualTo("Jane Doe");
        assertThat(message.body()).isEqualTo("My card was declined.");
        assertThat(message.body()).doesNotContain("evil", "<", ">");
        assertThat(message.attachments()).isEmpty();
        server.verify();
    }

    @Test
    void fetchNewMessages_preferPlainTextPartOverHtmlPart() {
        String listBody = """
                { "messages": [ { "id": "gmail-msg-multi", "threadId": "thread-multi" } ] }
                """;
        String fullBody = """
                {
                  "id": "gmail-msg-multi", "threadId": "thread-multi", "internalDate": "1735689600000",
                  "payload": {
                    "mimeType": "multipart/alternative",
                    "headers": [
                      { "name": "From", "value": "bob@example.com" },
                      { "name": "Subject", "value": "Question" }
                    ],
                    "parts": [
                      { "mimeType": "text/plain", "body": { "data": "%s" } },
                      { "mimeType": "text/html", "body": { "data": "%s" } }
                    ]
                  }
                }
                """.formatted(base64Url("Plain version"), base64Url("<p>HTML version</p>"));

        server.expect(requestTo(containsString("/messages?q=")))
                .andRespond(withSuccess(listBody, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/messages/gmail-msg-multi?format=full")))
                .andRespond(withSuccess(fullBody, MediaType.APPLICATION_JSON));

        List<InboundEmailMessage> messages = service.fetchNewMessages();

        assertThat(messages).hasSize(1);
        assertThat(messages.get(0).fromName()).isNull();
        assertThat(messages.get(0).body()).isEqualTo("Plain version");
        server.verify();
    }

    @Test
    void fetchNewMessages_withAllowedAttachment_downloadsItsContent() {
        String listBody = """
                { "messages": [ { "id": "gmail-msg-2", "threadId": "thread-2" } ] }
                """;
        String fullBody = """
                {
                  "id": "gmail-msg-2", "threadId": "thread-2", "internalDate": "1735689600000",
                  "payload": {
                    "mimeType": "multipart/mixed",
                    "headers": [
                      { "name": "From", "value": "bob@example.com" },
                      { "name": "Subject", "value": "Invoice attached" }
                    ],
                    "parts": [
                      { "mimeType": "text/plain", "body": { "data": "%s" } },
                      { "mimeType": "application/pdf", "filename": "invoice.pdf",
                        "body": { "attachmentId": "att-1", "size": 15 } }
                    ]
                  }
                }
                """.formatted(base64Url("See attached."));
        String attachmentBody = """
                { "size": 15, "data": "%s" }
                """.formatted(base64Url("hello-pdf-bytes"));

        server.expect(requestTo(containsString("/messages?q=")))
                .andRespond(withSuccess(listBody, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/messages/gmail-msg-2?format=full")))
                .andRespond(withSuccess(fullBody, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/messages/gmail-msg-2/attachments/att-1")))
                .andRespond(withSuccess(attachmentBody, MediaType.APPLICATION_JSON));

        List<InboundEmailMessage> messages = service.fetchNewMessages();

        assertThat(messages).hasSize(1);
        assertThat(messages.get(0).attachments()).hasSize(1);
        InboundAttachment attachment = messages.get(0).attachments().get(0);
        assertThat(attachment.fileName()).isEqualTo("invoice.pdf");
        assertThat(new String(attachment.contentBytes())).isEqualTo("hello-pdf-bytes");
        server.verify();
    }

    @Test
    void fetchNewMessages_oversizedAttachment_isSkippedWithoutDownloadingContent() {
        String listBody = """
                { "messages": [ { "id": "gmail-msg-3", "threadId": "thread-3" } ] }
                """;
        long tooLarge = attachmentProperties.getMaxFileSize().toBytes() + 1;
        String fullBody = """
                {
                  "id": "gmail-msg-3", "threadId": "thread-3", "internalDate": "1735689600000",
                  "payload": {
                    "mimeType": "multipart/mixed",
                    "headers": [
                      { "name": "From", "value": "big@example.com" },
                      { "name": "Subject", "value": "Big file" }
                    ],
                    "parts": [
                      { "mimeType": "text/plain", "body": { "data": "%s" } },
                      { "mimeType": "application/pdf", "filename": "huge.pdf",
                        "body": { "attachmentId": "att-2", "size": %d } }
                    ]
                  }
                }
                """.formatted(base64Url("huge attachment"), tooLarge);

        server.expect(requestTo(containsString("/messages?q=")))
                .andRespond(withSuccess(listBody, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/messages/gmail-msg-3?format=full")))
                .andRespond(withSuccess(fullBody, MediaType.APPLICATION_JSON));
        // Deliberately no stub for GET .../attachments/att-2 - if the service downloaded it
        // despite the size check, MockRestServiceServer fails this test on the unexpected request.

        List<InboundEmailMessage> messages = service.fetchNewMessages();

        assertThat(messages).hasSize(1);
        assertThat(messages.get(0).attachments()).isEmpty();
        server.verify();
    }

    @Test
    void fetchNewMessages_selfSentMessage_isSkipped() {
        String listBody = """
                { "messages": [ { "id": "gmail-msg-self", "threadId": "thread-self" } ] }
                """;
        String fullBody = """
                {
                  "id": "gmail-msg-self", "threadId": "thread-self", "internalDate": "1735689600000",
                  "payload": {
                    "mimeType": "text/plain",
                    "headers": [
                      { "name": "From", "value": "Support <SUPPORT@example.com>" },
                      { "name": "Subject", "value": "Your ticket was resolved" }
                    ],
                    "body": { "data": "%s" }
                  }
                }
                """.formatted(base64Url("some body"));

        server.expect(requestTo(containsString("/messages?q=")))
                .andRespond(withSuccess(listBody, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/messages/gmail-msg-self?format=full")))
                .andRespond(withSuccess(fullBody, MediaType.APPLICATION_JSON));

        List<InboundEmailMessage> messages = service.fetchNewMessages();

        assertThat(messages).isEmpty();
        server.verify();
    }

    @Test
    void fetchNewMessages_autoSubmittedMessage_isSkipped() {
        String listBody = """
                { "messages": [ { "id": "gmail-msg-auto", "threadId": "thread-auto" } ] }
                """;
        String fullBody = """
                {
                  "id": "gmail-msg-auto", "threadId": "thread-auto", "internalDate": "1735689600000",
                  "payload": {
                    "mimeType": "text/plain",
                    "headers": [
                      { "name": "From", "value": "auto@example.com" },
                      { "name": "Subject", "value": "Out of office" },
                      { "name": "Auto-Submitted", "value": "auto-replied" }
                    ],
                    "body": { "data": "%s" }
                  }
                }
                """.formatted(base64Url("I am out of office"));

        server.expect(requestTo(containsString("/messages?q=")))
                .andRespond(withSuccess(listBody, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/messages/gmail-msg-auto?format=full")))
                .andRespond(withSuccess(fullBody, MediaType.APPLICATION_JSON));

        List<InboundEmailMessage> messages = service.fetchNewMessages();

        assertThat(messages).isEmpty();
        server.verify();
    }

    @Test
    void markProcessed_sendsRemoveUnreadLabelModify() {
        server.expect(requestTo(containsString("/messages/gmail-msg-5/modify")))
                .andExpect(method(POST))
                .andExpect(header("Authorization", "Bearer fake-token"))
                .andRespond(withSuccess());

        InboundEmailMessage message = new InboundEmailMessage("gmail-msg-5", "int-5", "thread-5",
                "someone@example.com", null, "Subj", "body", null, List.of());

        service.markProcessed(message);

        server.verify();
    }

    @Test
    void notConfigured_returnsEmptyListWithoutMakingAnyRequest() {
        when(authenticator.isConfigured()).thenReturn(false);

        List<InboundEmailMessage> messages = service.fetchNewMessages();

        assertThat(messages).isEmpty();
    }

    @Test
    void firstPollEver_establishesBaselineFromNewestExistingMessage_andCreatesNoTickets() {
        when(mailPollStateService.getCheckpoint("GMAIL", "support@example.com")).thenReturn(Optional.empty());

        // The mailbox already has 100 old messages; the newest of them is this one.
        String listBody = """
                { "messages": [ { "id": "old-newest", "threadId": "thread-old" } ] }
                """;
        String fullBody = """
                {
                  "id": "old-newest", "threadId": "thread-old", "internalDate": "1735689600000",
                  "payload": {
                    "mimeType": "text/plain",
                    "headers": [ { "name": "From", "value": "someone@example.com" }, { "name": "Subject", "value": "Old" } ],
                    "body": { "data": "%s" }
                  }
                }
                """.formatted(base64Url("an old message"));

        server.expect(requestTo(containsString(BASE + "/messages")))
                .andExpect(method(GET))
                .andExpect(queryParam("q", "in%3Ainbox"))
                .andExpect(queryParam("maxResults", "1"))
                .andRespond(withSuccess(listBody, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/messages/old-newest?format=full")))
                .andRespond(withSuccess(fullBody, MediaType.APPLICATION_JSON));

        List<InboundEmailMessage> messages = service.fetchNewMessages();

        assertThat(messages).isEmpty();
        verify(mailPollStateService).initializeCheckpoint("GMAIL", "support@example.com",
                Instant.ofEpochMilli(1735689600000L));
        server.verify();
    }

    @Test
    void firstPollEver_emptyInbox_baselinesToNow() {
        when(mailPollStateService.getCheckpoint("GMAIL", "support@example.com")).thenReturn(Optional.empty());
        server.expect(requestTo(containsString(BASE + "/messages")))
                .andExpect(queryParam("q", "in%3Ainbox"))
                .andExpect(queryParam("maxResults", "1"))
                .andRespond(withSuccess("{ \"resultSizeEstimate\": 0 }", MediaType.APPLICATION_JSON));

        Instant before = Instant.now();
        List<InboundEmailMessage> messages = service.fetchNewMessages();
        Instant after = Instant.now();

        assertThat(messages).isEmpty();
        org.mockito.ArgumentCaptor<Instant> captor = org.mockito.ArgumentCaptor.forClass(Instant.class);
        verify(mailPollStateService).initializeCheckpoint(eq("GMAIL"), eq("support@example.com"), captor.capture());
        assertThat(captor.getValue()).isBetween(before, after);
        server.verify();
    }

    @Test
    void messageArrivingAfterBaselineInitialization_isDetectedAsNewOnTheNextPoll() {
        // Models the exact end-to-end narrative: a baseline was already established earlier
        // (checkpoint exists), and a genuinely new customer email then arrives after it.
        Instant baseline = Instant.parse("2026-08-28T16:30:00Z");
        Instant customerEmailArrivedAt = Instant.parse("2026-08-28T16:35:00Z");
        when(mailPollStateService.getCheckpoint("GMAIL", "support@example.com")).thenReturn(Optional.of(baseline));

        String listBody = """
                { "messages": [ { "id": "gmail-msg-post-baseline" } ] }
                """;
        String fullBody = """
                {
                  "id": "gmail-msg-post-baseline", "threadId": "thread-post-baseline",
                  "internalDate": "%d",
                  "payload": {
                    "mimeType": "text/plain",
                    "headers": [
                      { "name": "From", "value": "customer-test@gmail.com" },
                      { "name": "Subject", "value": "Gmail integration live test" }
                    ],
                    "body": { "data": "%s" }
                  }
                }
                """.formatted(customerEmailArrivedAt.toEpochMilli(), base64Url("I cannot upload an invoice."));

        server.expect(requestTo(containsString(BASE + "/messages")))
                .andExpect(queryParam("q", "in%3Ainbox%20after%3A" + baseline.getEpochSecond()))
                .andRespond(withSuccess(listBody, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/messages/gmail-msg-post-baseline?format=full")))
                .andRespond(withSuccess(fullBody, MediaType.APPLICATION_JSON));

        List<InboundEmailMessage> messages = service.fetchNewMessages();

        assertThat(messages).hasSize(1);
        assertThat(messages.get(0).fromEmail()).isEqualTo("customer-test@gmail.com");
        assertThat(messages.get(0).receivedAt()).isEqualTo(customerEmailArrivedAt);
        verify(mailPollStateService, never()).initializeCheckpoint(any(), any(), any());
        server.verify();
    }

    @Test
    void oldUnreadMessageAtOrBeforeCheckpoint_isIgnoredEvenIfGmailReturnsIt() {
        // Checkpoint is AFTER the fixture message's internalDate (1735689600000) - simulating
        // Gmail's whole-second `after:` query granularity handing back a boundary message. The
        // client-side isAfter(since) check must still filter it out.
        when(mailPollStateService.getCheckpoint("GMAIL", "support@example.com"))
                .thenReturn(Optional.of(Instant.parse("2025-01-02T00:00:00Z")));

        String listBody = """
                { "messages": [ { "id": "gmail-msg-old-unread", "threadId": "thread-old-unread" } ] }
                """;
        String fullBody = """
                {
                  "id": "gmail-msg-old-unread", "threadId": "thread-old-unread", "internalDate": "1735689600000",
                  "payload": {
                    "mimeType": "text/plain",
                    "headers": [ { "name": "From", "value": "someone@example.com" }, { "name": "Subject", "value": "Old unread" } ],
                    "body": { "data": "%s" }
                  }
                }
                """.formatted(base64Url("still unread from ages ago"));

        server.expect(requestTo(containsString("/messages?q=")))
                .andRespond(withSuccess(listBody, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/messages/gmail-msg-old-unread?format=full")))
                .andRespond(withSuccess(fullBody, MediaType.APPLICATION_JSON));

        List<InboundEmailMessage> messages = service.fetchNewMessages();

        assertThat(messages).isEmpty();
        verify(mailPollStateService, never()).initializeCheckpoint(any(), any(), any());
        server.verify();
    }

    @Test
    void fetchNewMessages_queriesGmailWithAfterCheckpointEpochSeconds() {
        server.expect(requestTo(containsString(BASE + "/messages")))
                .andExpect(queryParam("q", "in%3Ainbox%20after%3A" + CHECKPOINT_BEFORE_FIXTURES.getEpochSecond()))
                .andRespond(withSuccess("{ \"resultSizeEstimate\": 0 }", MediaType.APPLICATION_JSON));

        List<InboundEmailMessage> messages = service.fetchNewMessages();

        assertThat(messages).isEmpty();
        server.verify();
    }

    @Test
    void fetchNewMessages_returnsOldestFirst_regardlessOfGmailsNewestFirstOrder() {
        String listBody = """
                { "messages": [ { "id": "newer" }, { "id": "older" } ] }
                """;
        String newerBody = """
                { "id": "newer", "threadId": "t-newer", "internalDate": "1735776000000",
                  "payload": { "mimeType": "text/plain",
                    "headers": [ { "name": "From", "value": "a@example.com" }, { "name": "Subject", "value": "Newer" } ],
                    "body": { "data": "%s" } } }
                """.formatted(base64Url("newer body"));
        String olderBody = """
                { "id": "older", "threadId": "t-older", "internalDate": "1735689600000",
                  "payload": { "mimeType": "text/plain",
                    "headers": [ { "name": "From", "value": "b@example.com" }, { "name": "Subject", "value": "Older" } ],
                    "body": { "data": "%s" } } }
                """.formatted(base64Url("older body"));

        server.expect(requestTo(containsString("/messages?q=")))
                .andRespond(withSuccess(listBody, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/messages/newer?format=full")))
                .andRespond(withSuccess(newerBody, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/messages/older?format=full")))
                .andRespond(withSuccess(olderBody, MediaType.APPLICATION_JSON));

        List<InboundEmailMessage> messages = service.fetchNewMessages();

        assertThat(messages).extracting(InboundEmailMessage::providerMessageId).containsExactly("older", "newer");
        server.verify();
    }

    @Test
    void advanceCheckpoint_withInstant_delegatesToMailPollStateService() {
        Instant handledThrough = Instant.parse("2025-06-01T00:00:00Z");

        service.advanceCheckpoint(handledThrough);

        verify(mailPollStateService).advanceCheckpoint("GMAIL", "support@example.com", handledThrough);
    }

    @Test
    void advanceCheckpoint_withNull_doesNothing() {
        service.advanceCheckpoint(null);

        verify(mailPollStateService, never()).advanceCheckpoint(any(), any(), any());
    }
}
