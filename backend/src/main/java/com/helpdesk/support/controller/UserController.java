package com.helpdesk.support.controller;

import com.helpdesk.support.dto.response.UserSummaryResponse;
import com.helpdesk.support.entity.enums.Role;
import com.helpdesk.support.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public ResponseEntity<List<UserSummaryResponse>> getUsers(@RequestParam(required = false) Role role) {
        return ResponseEntity.ok(userService.getUsers(role));
    }
}
