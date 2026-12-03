package com.examguard.common.security;

import com.examguard.common.domain.AppUser;
import com.examguard.common.domain.Exam;
import com.examguard.common.domain.ExamStatus;
import com.examguard.common.domain.Role;
import com.examguard.common.repo.AppUserRepository;
import com.examguard.common.repo.ExamRepository;
import java.time.Instant;
import java.util.Optional;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("dev")
public class DevDataSeeder implements ApplicationRunner {

    public static final String DEMO_EXAM_TITLE = "Demo Page-Integrity Exam";

    private final AppUserRepository userRepository;
    private final ExamRepository examRepository;
    private final PasswordEncoder passwordEncoder;

    public DevDataSeeder(
        AppUserRepository userRepository,
        ExamRepository examRepository,
        PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.examRepository = examRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        AppUser admin = seedUser("admin", "admin123", "System Admin", Role.ADMIN);
        seedUser("proctor1", "proctor123", "Proctor One", Role.PROCTOR);
        seedUser("proctor2", "proctor123", "Proctor Two", Role.PROCTOR);
        for (int i = 1; i <= 5; i++) {
            seedUser("candidate" + i, "cand123", "Candidate " + i, Role.CANDIDATE);
        }

        if (examRepository.findByTitle(DEMO_EXAM_TITLE).isEmpty()) {
            Exam exam = new Exam();
            exam.setTitle(DEMO_EXAM_TITLE);
            exam.setDescription("Controlled 5-question demo exam for first-party page integrity monitoring.");
            exam.setStatus(ExamStatus.DRAFT);
            exam.setDurationMinutes(60);
            exam.setNoticeVersion(1);
            exam.setNoticeText(
                "During this demo exam, only first-party page-integrity signals (tab visibility changes, "
                    + "window focus changes, fullscreen exits, and unexpected DOM elements inside the exam container) "
                    + "are recorded as advisory cues for human review. No keystrokes, clipboard data, screenshots, "
                    + "or other-tab information are collected."
            );
            exam.setCreatedBy(admin.getId());
            exam.setCreatedAt(Instant.now());
            examRepository.save(exam);
        }
    }

    private AppUser seedUser(String username, String rawPassword, String displayName, Role role) {
        Optional<AppUser> existing = userRepository.findByUsername(username);
        if (existing.isPresent()) {
            return existing.get();
        }
        AppUser user = new AppUser(username, passwordEncoder.encode(rawPassword), displayName, role);
        return userRepository.save(user);
    }
}
