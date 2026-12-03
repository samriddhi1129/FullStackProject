package com.examguard.admin.service;

import com.examguard.admin.dto.ExamRequest;
import com.examguard.admin.dto.UpdateExamStatusRequest;
import com.examguard.common.domain.ExamStatus;
import com.examguard.common.dto.ExamDto;
import com.examguard.common.dto.PagedResponse;
import java.util.UUID;

public interface ExamService {

    ExamDto createExam(ExamRequest request);

    PagedResponse<ExamDto> listExams(ExamStatus status, int page, int size);

    ExamDto getExam(UUID id);

    ExamDto updateExam(UUID id, ExamRequest request);

    ExamDto updateExamStatus(UUID id, UpdateExamStatusRequest request);

    void deleteExam(UUID id);
}
