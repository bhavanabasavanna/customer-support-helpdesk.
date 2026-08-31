package com.helpdesk.support.email;

import com.helpdesk.support.entity.Ticket;
import com.helpdesk.support.entity.User;
import com.helpdesk.support.entity.enums.Role;
import com.helpdesk.support.entity.enums.TicketPriority;
import com.helpdesk.support.entity.enums.TicketSource;
import com.helpdesk.support.entity.enums.TicketStatus;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EmailTemplatesTest {

    /**
     * The email sent to an ADDITIONAL reporter when their report is linked to an existing ticket
     * must never leak the primary requester's identity, the ticket's original description
     * (which could contain another customer's private details), or anything beyond the ticket's
     * own number/subject/status - see TicketService#linkAdditionalReporter's javadoc and the
     * product's privacy requirement.
     */
    @Test
    void reportLinkedToExistingTicket_neverMentionsThePrimaryRequesterOrAnyOtherPrivateDetail() {
        User primaryCustomer = new User();
        primaryCustomer.setId(1L);
        primaryCustomer.setName("Primary Customer");
        primaryCustomer.setEmail("primary-customer@secretcorp.example");
        primaryCustomer.setRole(Role.CUSTOMER);

        Ticket ticket = new Ticket();
        ticket.setId(10L);
        ticket.setTicketNumber("TKT-000010");
        ticket.setSubject("Invoice upload failing");
        ticket.setDescription("Customer cannot upload invoice for account 555-1234, please call back urgently.");
        ticket.setCustomer(primaryCustomer);
        ticket.setPriority(TicketPriority.MEDIUM);
        ticket.setStatus(TicketStatus.OPEN);
        ticket.setSource(TicketSource.EMAIL);

        EmailContent content = EmailTemplates.reportLinkedToExistingTicket(ticket);

        assertThat(content.subject()).contains("TKT-000010");
        assertThat(content.htmlBody()).contains("TKT-000010");
        assertThat(content.htmlBody()).contains("Invoice upload failing");

        assertThat(content.subject()).doesNotContain("primary-customer@secretcorp.example");
        assertThat(content.htmlBody()).doesNotContain("primary-customer@secretcorp.example");
        assertThat(content.htmlBody()).doesNotContain("Primary Customer");
        assertThat(content.htmlBody()).doesNotContain("555-1234");
        assertThat(content.htmlBody()).doesNotContain("please call back urgently");
    }
}
