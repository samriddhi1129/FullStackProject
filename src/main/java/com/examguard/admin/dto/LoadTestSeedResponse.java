package com.examguard.admin.dto;

import java.util.List;
import java.util.UUID;

public record LoadTestSeedResponse(
    UUID examId,
    String candidateUsernamePrefix,
    String password,
    List<String> proctorUsernames
) {
}
