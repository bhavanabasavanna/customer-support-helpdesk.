package com.helpdesk.support.repository;

import com.helpdesk.support.entity.TicketCorrelationLog;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketCorrelationLogRepository extends JpaRepository<TicketCorrelationLog, Long> {

    void deleteByMatchedTicketId(Long matchedTicketId);
}
