package com.helpdesk.support.repository;

import com.helpdesk.support.entity.MailPollState;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface MailPollStateRepository extends JpaRepository<MailPollState, Long> {

    Optional<MailPollState> findByProviderAndMailbox(String provider, String mailbox);
}
