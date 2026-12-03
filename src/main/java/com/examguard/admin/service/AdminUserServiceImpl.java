package com.examguard.admin.service;

import com.examguard.admin.dto.CreateUserRequest;
import com.examguard.common.domain.AppUser;
import com.examguard.common.domain.Role;
import com.examguard.common.dto.AuthUserDto;
import com.examguard.common.dto.DtoMapper;
import com.examguard.common.dto.PagedResponse;
import com.examguard.common.error.ConflictException;
import com.examguard.common.repo.AppUserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminUserServiceImpl implements AdminUserService {

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public AdminUserServiceImpl(
        AppUserRepository userRepository,
        PasswordEncoder passwordEncoder,
        AuditService auditService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    @Override
    @Transactional
    public AuthUserDto createUser(CreateUserRequest request) {
        String username = request.username().trim();
        if (userRepository.existsByUsername(username)) {
            throw new ConflictException("Username already exists: " + username);
        }

        AppUser user = new AppUser(
            username,
            passwordEncoder.encode(request.password()),
            request.displayName().trim(),
            request.role()
        );
        try {
            AppUser saved = userRepository.save(user);
            auditService.record(
                "USER_CREATED", "USER", saved.getId().toString(),
                "Created user '" + saved.getUsername() + "' with role " + saved.getRole());
            return DtoMapper.toAuthUser(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Username already exists: " + username);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<AuthUserDto> listUsers(Role role, String q, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.ASC, "username"));
        String query = (q == null || q.isBlank()) ? null : q.trim();
        Page<AppUser> users = userRepository.findFiltered(role, query, pageable);
        return DtoMapper.toPagedResponse(users.map(DtoMapper::toAuthUser));
    }
}
