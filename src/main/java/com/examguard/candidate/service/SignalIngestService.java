package com.examguard.candidate.service;

import com.examguard.candidate.dto.SignalBatchRequest;
import com.examguard.candidate.dto.SignalBatchResponse;
import java.util.UUID;

public interface SignalIngestService {

    SignalBatchResponse ingestBatch(UUID sessionId, UUID candidateId, SignalBatchRequest request);
}
