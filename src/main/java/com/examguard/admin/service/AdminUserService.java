package com.examguard.admin.service;

import com.examguard.admin.dto.CreateUserRequest;
import com.examguard.common.domain.Role;
import com.examguard.common.dto.AuthUserDto;
import com.examguard.common.dto.PagedResponse;

public interface AdminUserService {

    AuthUserDto createUser(CreateUserRequest request);

    PagedResponse<AuthUserDto> listUsers(Role role, String q, int page, int size);
}
