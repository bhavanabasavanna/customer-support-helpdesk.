package com.helpdesk.support.repository;

import com.helpdesk.support.entity.User;
import com.helpdesk.support.entity.enums.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    List<User> findByRole(Role role);

    List<User> findByRoleIn(List<Role> roles);

    List<User> findByRoleAndActiveTrueOrderByIdAsc(Role role);

    Optional<User> findByEmailIgnoreCase(String email);

    Optional<User> findByInviteTokenHash(String inviteTokenHash);
}
