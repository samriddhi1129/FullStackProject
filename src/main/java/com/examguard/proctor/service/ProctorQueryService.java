package com.examguard.proctor.service;

import com.examguard.common.domain.FlagStatus;
import com.examguard.common.domain.SessionStatus;
import com.examguard.common.domain.Severity;
import com.examguard.common.dto.FlagDto;
import com.examguard.common.dto.PagedResponse;
import com.examguard.common.dto.SessionSummaryDto;
import com.examguard.proctor.dto.ProctorExamSummaryDto;
import java.util.List;
import java.util.UUID;

public interface ProctorQueryService {

    List<ProctorExamSummaryDto> listProctorExams();

    PagedResponse<SessionSummaryDto> listExamSessions(
        UUID examId,
        SessionStatus status,
        Integer minRisk,
        String q,
        String sort,
        int page,
        int size
    );

    SessionSummaryDto getProctorSession(UUID sessionId);

    PagedResponse<FlagDto> listExamFlags(
        UUID examId,
        FlagStatus status,
        Severity severity,
        UUID sessionId,
        String sort,
        int page,
        int size
    );

    String exportFlagsCsv(UUID examId);
}
