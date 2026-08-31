package com.helpdesk.support.repository;

import com.helpdesk.support.entity.EmailLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EmailLogRepository extends JpaRepository<EmailLog, Long> {

    List<EmailLog> findByTicketIdOrderByCreatedAtDesc(Long ticketId);

    void deleteByTicketId(Long ticketId);
}
