package com.helpdesk.support.service;

import com.helpdesk.support.entity.User;
import com.helpdesk.support.entity.enums.Role;
import com.helpdesk.support.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Covers UserService.findOrCreateCustomer - shared by manual ticket creation (TicketService) and
 * inbound email (EmailToTicketService), so it's tested once here rather than duplicated in both.
 */
class UserServiceTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserService service = new UserService(userRepository);

    @Test
    void existingCustomer_isReusedByEmail_caseInsensitive() {
        User existing = new User();
        existing.setId(1L);
        existing.setEmail("jane@example.com");
        existing.setName("Jane Doe");
        when(userRepository.findByEmailIgnoreCase("jane@example.com")).thenReturn(Optional.of(existing));

        User result = service.findOrCreateCustomer("JANE@example.com", "Someone Else");

        assertThat(result).isSameAs(existing);
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void newCustomer_isCreatedWithProvidedDisplayName() {
        when(userRepository.findByEmailIgnoreCase("new@example.com")).thenReturn(Optional.empty());
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        User result = service.findOrCreateCustomer("New@Example.com", "New Customer");

        assertThat(result.getEmail()).isEqualTo("new@example.com");
        assertThat(result.getName()).isEqualTo("New Customer");
        assertThat(result.getRole()).isEqualTo(Role.CUSTOMER);
    }

    @Test
    void newCustomer_withoutDisplayName_derivesNameFromLocalPart() {
        when(userRepository.findByEmailIgnoreCase("jane.doe@example.com")).thenReturn(Optional.empty());
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        User result = service.findOrCreateCustomer("jane.doe@example.com", null);

        assertThat(result.getName()).isEqualTo("Jane.doe");
    }

    @Test
    void concurrentCreationRace_reReadsTheRowThatWon_insteadOfFailing() {
        when(userRepository.findByEmailIgnoreCase("race@example.com"))
                .thenReturn(Optional.empty(), Optional.of(existingAfterRace()));
        when(userRepository.saveAndFlush(any(User.class))).thenThrow(new DataIntegrityViolationException("unique violation"));

        User result = service.findOrCreateCustomer("race@example.com", "Racer");

        assertThat(result.getId()).isEqualTo(99L);
    }

    private User existingAfterRace() {
        User user = new User();
        user.setId(99L);
        user.setEmail("race@example.com");
        user.setName("Racer");
        return user;
    }
}
