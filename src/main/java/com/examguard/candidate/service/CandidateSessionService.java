package com.examguard.candidate.service;

import com.examguard.candidate.dto.AckNoticeRequest;
import com.examguard.candidate.dto.ExamPaperResponse;
import com.examguard.candidate.dto.StartSessionResult;
import com.examguard.common.dto.SessionSummaryDto;
import java.util.UUID;

public interface CandidateSessionService {

    StartSessionResult startOrResumeSession(UUID examId, UUID candidateId);

    SessionSummaryDto ackNotice(UUID sessionId, UUID candidateId, AckNoticeRequest request);

    ExamPaperResponse getPaper(UUID sessionId, UUID candidateId);

    SessionSummaryDto endSession(UUID sessionId, UUID candidateId);

    SessionSummaryDto getSession(UUID sessionId, UUID candidateId);
}
