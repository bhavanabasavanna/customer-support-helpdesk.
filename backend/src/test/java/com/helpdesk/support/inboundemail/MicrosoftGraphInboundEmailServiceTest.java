package com.helpdesk.support.inboundemail;

import com.helpdesk.support.config.AttachmentProperties;
import com.helpdesk.support.config.MicrosoftGraphProperties;
import com.helpdesk.support.graph.MicrosoftGraphAuthenticator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Verifies MicrosoftGraphInboundEmailService's request construction and JSON-shape parsing
 * against realistic Graph payloads, using MockRestServiceServer to simulate Graph's HTTP API.
 *
 * This is MOCKED verification only. No real Microsoft Graph endpoint, tenant, or credentials
 * are involved anywhere in this test - it proves the parsing/mapping/screening logic is
 * correct against the documented Graph JSON shape, not that a real Exchange Online mailbox
 * would behave identically. See docs/inbound-email.md for what a genuine live-Graph test
 * would additionally require.
 */
class MicrosoftGraphInboundEmailServiceTest {

    private AttachmentProperties attachmentProperties;
    private MicrosoftGraphAuthenticator authenticator;
    private MockRestServiceServer server;
    private MicrosoftGraphInboundEmailService service;

    @BeforeEach
    void setUp() {
        MicrosoftGraphProperties properties = new MicrosoftGraphProperties();
        properties.setTenantId("tenant");
        properties.setClientId("client");
        properties.setClientSecret("secret");
        properties.setSupportEmail("support@example.com");

        authenticator = mock(MicrosoftGraphAuthenticator.class);
        when(authenticator.isConfigured()).thenReturn(true);
        when(authenticator.acquireAccessToken()).thenReturn("fake-token");

        attachmentProperties = new AttachmentProperties();

        RestClient.Builder restClientBuilder = RestClient.builder();
        server = MockRestServiceServer.bindTo(restClientBuilder).build();

        service = new MicrosoftGraphInboundEmailService(properties, authenticator, attachmentProperties, restClientBuilder);
    }

    @Test
    void fetchNewMessages_parsesHtmlBodyIntoSafePlainText() {
        String listBody = """
                {
                  "value": [
                    {
                      "id": "graph-msg-1",
                      "internetMessageId": "<abc@mail.example.com>",
                      "conversationId": "conv-1",
                      "subject": "Payment failed",
                      "receivedDateTime": "2026-01-01T10:00:00Z",
                      "from": { "emailAddress": { "name": "Jane Doe", "address": "JANE@example.com" } },
                      "body": { "contentType": "html", "content": "<p>My <b>card</b> was declined.</p><script>evil()</script>" },
                      "hasAttachments": false
                    }
                  ]
                }
                """;
        // RestClient's default UriBuilderFactory percent-encodes '@' to %40 in a path segment -
        // this is standard, correct URL encoding (Graph decodes it back to '@' server-side), not
        // a bug, so the assertion matches the encoded form actually sent over the wire.
        server.expect(requestTo(containsString("/v1.0/users/support%40example.com/mailFolders/Inbox/messages")))
                .andExpect(method(GET))
                .andExpect(header("Authorization", "Bearer fake-token"))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam("$filter", "isRead%20eq%20false"))
                .andRespond(withSuccess(listBody, MediaType.APPLICATION_JSON));

        List<InboundEmailMessage> messages = service.fetchNewMessages();

        assertThat(messages).hasSize(1);
        InboundEmailMessage message = messages.get(0);
        assertThat(message.providerMessageId()).isEqualTo("graph-msg-1");
        assertThat(message.internetMessageId()).isEqualTo("<abc@mail.example.com>");
        assertThat(message.conversationId()).isEqualTo("conv-1");
        assertThat(message.fromEmail()).isEqualTo("jane@example.com");
        assertThat(message.fromName()).isEqualTo("Jane Doe");
        assertThat(message.body()).isEqualTo("My card was declined.");
        assertThat(message.body()).doesNotContain("evil", "<", ">");
        assertThat(message.attachments()).isEmpty();
        server.verify();
    }

    @Test
    void fetchNewMessages_withAllowedAttachment_downloadsItsContent() {
        String listBody = """
                {
                  "value": [
                    {
                      "id": "graph-msg-2", "internetMessageId": "<def@mail.example.com>", "conversationId": "conv-2",
                      "subject": "Invoice attached", "receivedDateTime": "2026-01-01T11:00:00Z",
                      "from": { "emailAddress": { "name": "Bob", "address": "bob@example.com" } },
                      "body": { "contentType": "text", "content": "See attached." }, "hasAttachments": true
                    }
                  ]
                }
                """;
        String attachmentListBody = """
                { "value": [ { "id": "att-1", "name": "invoice.pdf", "contentType": "application/pdf", "size": 15,
                  "@odata.type": "#microsoft.graph.fileAttachment" } ] }
                """;
        String fileContent = Base64.getEncoder().encodeToString("hello-pdf-bytes".getBytes());
        String attachmentFullBody = """
                { "id": "att-1", "name": "invoice.pdf", "contentType": "application/pdf", "size": 15,
                  "contentBytes": "%s", "@odata.type": "#microsoft.graph.fileAttachment" }
                """.formatted(fileContent);

        server.expect(requestTo(containsString("/mailFolders/Inbox/messages")))
                .andRespond(withSuccess(listBody, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/messages/graph-msg-2/attachments?")))
                .andRespond(withSuccess(attachmentListBody, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/messages/graph-msg-2/attachments/att-1")))
                .andRespond(withSuccess(attachmentFullBody, MediaType.APPLICATION_JSON));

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
                {
                  "value": [
                    {
                      "id": "graph-msg-3", "internetMessageId": "<ghi@mail.example.com>", "conversationId": "conv-3",
                      "subject": "Big file", "receivedDateTime": "2026-01-01T12:00:00Z",
                      "from": { "emailAddress": { "name": "Big Sender", "address": "big@example.com" } },
                      "body": { "contentType": "text", "content": "huge attachment" }, "hasAttachments": true
                    }
                  ]
                }
                """;
        long tooLarge = attachmentProperties.getMaxFileSize().toBytes() + 1;
        String attachmentListBody = """
                { "value": [ { "id": "att-2", "name": "huge.pdf", "contentType": "application/pdf", "size": %d,
                  "@odata.type": "#microsoft.graph.fileAttachment" } ] }
                """.formatted(tooLarge);

        server.expect(requestTo(containsString("/mailFolders/Inbox/messages")))
                .andRespond(withSuccess(listBody, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/messages/graph-msg-3/attachments?")))
                .andRespond(withSuccess(attachmentListBody, MediaType.APPLICATION_JSON));
        // Deliberately no stub for GET .../attachments/att-2 - if the service downloaded it
        // despite the size check, MockRestServiceServer fails this test on the unexpected request.

        List<InboundEmailMessage> messages = service.fetchNewMessages();

        assertThat(messages).hasSize(1);
        assertThat(messages.get(0).attachments()).isEmpty();
        server.verify();
    }

    @Test
    void markProcessed_sendsIsReadPatch() {
        server.expect(requestTo(containsString("/messages/graph-msg-4")))
                .andExpect(method(PATCH))
                .andExpect(header("Authorization", "Bearer fake-token"))
                .andRespond(withSuccess());

        InboundEmailMessage message = new InboundEmailMessage("graph-msg-4", "int-4", null,
                "someone@example.com", null, "Subj", "body", Instant.now(), List.of());

        service.markProcessed(message);

        server.verify();
    }

    @Test
    void notConfigured_returnsEmptyListWithoutMakingAnyRequest() {
        when(authenticator.isConfigured()).thenReturn(false);

        List<InboundEmailMessage> messages = service.fetchNewMessages();

        assertThat(messages).isEmpty();
    }
}
