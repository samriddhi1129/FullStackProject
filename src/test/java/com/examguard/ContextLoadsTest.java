package com.examguard;

import static org.assertj.core.api.Assertions.assertThat;

import com.examguard.common.domain.ExamStatus;
import com.examguard.common.repo.AppUserRepository;
import com.examguard.common.repo.ExamRepository;
import com.examguard.common.security.DevDataSeeder;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class ContextLoadsTest {

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private ExamRepository examRepository;

    @Test
    void contextLoadsAndDevDataSeeded() {
        assertThat(userRepository.findByUsername("admin")).isPresent();
        assertThat(userRepository.findByUsername("proctor1")).isPresent();
        assertThat(userRepository.findByUsername("proctor2")).isPresent();
        for (int i = 1; i <= 5; i++) {
            assertThat(userRepository.findByUsername("candidate" + i)).isPresent();
        }
        assertThat(examRepository.findByTitle(DevDataSeeder.DEMO_EXAM_TITLE))
            .isPresent()
            .get()
            .satisfies(exam -> {
                assertThat(exam.getStatus()).isEqualTo(ExamStatus.DRAFT);
                assertThat(exam.getNoticeVersion()).isEqualTo(1);
                assertThat(exam.getNoticeText()).hasSizeGreaterThanOrEqualTo(20);
            });
    }
}
