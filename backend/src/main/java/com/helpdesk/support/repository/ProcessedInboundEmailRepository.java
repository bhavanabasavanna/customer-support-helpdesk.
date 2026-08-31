package com.helpdesk.support.repository;

import com.helpdesk.support.entity.ProcessedInboundEmail;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedInboundEmailRepository extends JpaRepository<ProcessedInboundEmail, Long> {

    boolean existsByInternetMessageId(String internetMessageId);

    boolean existsByProviderMessageId(String providerMessageId);

    void deleteByTicketId(Long ticketId);
}
