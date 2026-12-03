package com.examguard.admin.service;

import com.examguard.admin.dto.LoadTestSeedRequest;
import com.examguard.admin.dto.LoadTestSeedResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface LoadTestService {

    LoadTestSeedResponse seedLoadTest(LoadTestSeedRequest request);

    void cleanupLoadTest(UUID examId);

    List<Map<String, Object>> listResults();

    Map<String, Object> getResult(String id);
}
