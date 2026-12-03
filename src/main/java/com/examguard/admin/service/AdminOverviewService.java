package com.examguard.admin.service;

import com.examguard.admin.dto.AuditLogDto;
import com.examguard.admin.dto.ExamOverviewDto;
import com.examguard.common.dto.PagedResponse;
import java.util.UUID;

public interface AdminOverviewService {

    ExamOverviewDto getExamOverview(UUID examId);

    PagedResponse<AuditLogDto> getAuditLog(int page, int size);
}
