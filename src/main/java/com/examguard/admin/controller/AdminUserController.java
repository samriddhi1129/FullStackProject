package com.examguard.admin.controller;

import com.examguard.admin.service.AdminUserService;
import com.examguard.common.dto.AuthUserDto;
import com.examguard.common.dto.PagedResponse;
import com.examguard.common.error.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/users")
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {

    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AuthUserDto createUser() {
        throw ApiException.notImplemented("POST /api/admin/users");
    }

    @GetMapping
    public PagedResponse<AuthUserDto> listUsers() {
        throw ApiException.notImplemented("GET /api/admin/users");
    }
}
