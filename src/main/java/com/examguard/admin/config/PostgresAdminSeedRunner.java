package com.examguard.admin.config;

import com.examguard.common.domain.AppUser;
import com.examguard.common.domain.Role;
import com.examguard.common.repo.AppUserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("pg")
public class PostgresAdminSeedRunner implements ApplicationRunner {

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminPassword;

    public PostgresAdminSeedRunner(
        AppUserRepository userRepository,
        PasswordEncoder passwordEncoder,
        @Value("${examguard.admin.seed-password:admin123}") String adminPassword
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.findByUsername("admin").isEmpty()) {
            userRepository.save(new AppUser(
                "admin",
                passwordEncoder.encode(adminPassword),
                "System Admin",
                Role.ADMIN
            ));
        }
    }
}
