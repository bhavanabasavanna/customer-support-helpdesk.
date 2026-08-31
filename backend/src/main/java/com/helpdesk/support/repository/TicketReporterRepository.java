package com.helpdesk.support.repository;

import com.helpdesk.support.entity.TicketReporter;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TicketReporterRepository extends JpaRepository<TicketReporter, Long> {

    boolean existsByTicketIdAndReporterId(Long ticketId, Long reporterId);

    List<TicketReporter> findByTicketIdOrderByReportedAtAsc(Long ticketId);

    void deleteByTicketId(Long ticketId);
}
