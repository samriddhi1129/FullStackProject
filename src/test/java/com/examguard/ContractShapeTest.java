package com.examguard;

import static org.assertj.core.api.Assertions.assertThat;

import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.domain.ExamStatus;
import com.examguard.common.domain.FlagStatus;
import com.examguard.common.domain.Role;
import com.examguard.common.domain.SessionStatus;
import com.examguard.common.domain.Severity;
import com.examguard.common.domain.SignalType;
import com.examguard.common.dto.AssignmentDto;
import com.examguard.common.dto.AuthUserDto;
import com.examguard.common.dto.ExamDto;
import com.examguard.common.dto.FlagDto;
import com.examguard.common.dto.PagedResponse;
import com.examguard.common.dto.ReviewDto;
import com.examguard.common.dto.SessionSummaryDto;
import com.examguard.common.dto.SignalDto;
import com.examguard.common.dto.TimelineItemDto;
import com.examguard.common.dto.TimelineItemKind;
import com.examguard.common.dto.UserRefDto;
import com.examguard.common.dto.WsEventEnvelope;
import com.examguard.common.dto.WsEventType;
import com.examguard.common.error.ApiError;
import com.examguard.common.error.ErrorCode;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class ContractShapeTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
    private static final UUID ID_1 = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID ID_2 = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID ID_3 = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void allContractDtosMatchExactFieldNamesAndIsoDates() throws Exception {
        UserRefDto userRef = new UserRefDto(ID_2, "candidate1", "Candidate 1");

        JsonNode authUserJson = toJson(new AuthUserDto(ID_1, "admin", "System Admin", Role.ADMIN));
        assertFieldNames(authUserJson, Set.of("id", "username", "displayName", "role"));

        JsonNode examJson = toJson(new ExamDto(
            ID_1, "Demo Exam", "Desc", ExamStatus.DRAFT, NOW, NOW, 60, 1, "Notice text here...", NOW));
        assertFieldNames(examJson, Set.of(
            "id", "title", "description", "status", "startsAt", "endsAt",
            "durationMinutes", "noticeVersion", "noticeText", "createdAt"));
        assertThat(examJson.get("createdAt").isTextual()).isTrue();
        assertThat(examJson.get("createdAt").asText()).isEqualTo("2026-01-01T10:00:00Z");

        JsonNode assignmentJson = toJson(new AssignmentDto(ID_1, ID_3, userRef, AssignmentRole.CANDIDATE, NOW));
        assertFieldNames(assignmentJson, Set.of("id", "examId", "user", "assignmentRole", "createdAt"));
        assertFieldNames(assignmentJson.get("user"), Set.of("id", "username", "displayName"));

        JsonNode sessionJson = toJson(new SessionSummaryDto(
            ID_1, ID_3, userRef, SessionStatus.ACTIVE, NOW, null, NOW, 60, 4, 1, Severity.HIGH));
        assertFieldNames(sessionJson, Set.of(
            "id", "examId", "candidate", "status", "startedAt", "endedAt",
            "lastSignalAt", "riskScore", "signalCount", "flagCount", "maxSeverity"));
        assertFieldNames(sessionJson.get("candidate"), Set.of("id", "username", "displayName"));

        JsonNode signalJson = toJson(new SignalDto(
            ID_1, ID_2, SignalType.DOM_ELEMENT_ADDED, NOW, NOW, Map.of("tag", "div"), 60, "R1_OVERLAY", ID_3));
        assertFieldNames(signalJson, Set.of(
            "id", "sessionId", "type", "clientTime", "serverTime", "payload", "score", "ruleId", "flagId"));

        FlagDto flagDto = new FlagDto(
            ID_1, ID_2, ID_3, userRef, "R1_OVERLAY", Severity.HIGH, 60, FlagStatus.OPEN,
            "High z-index overlay", "Full-viewport fixed element appeared above exam content",
            true, NOW, NOW, 1, NOW, NOW);
        JsonNode flagJson = toJson(flagDto);
        assertFieldNames(flagJson, Set.of(
            "id", "sessionId", "examId", "candidate", "ruleId", "severity", "score", "status",
            "title", "summary", "advisory", "firstSignalAt", "lastSignalAt", "signalCount", "createdAt", "updatedAt"));
        assertThat(flagJson.get("advisory").asBoolean()).isTrue();
        assertFieldNames(flagJson.get("candidate"), Set.of("id", "username", "displayName"));

        JsonNode reviewJson = toJson(new ReviewDto(ID_1, ID_2, userRef, FlagStatus.CONFIRMED, "Reviewed note", NOW));
        assertFieldNames(reviewJson, Set.of("id", "flagId", "reviewer", "statusSet", "note", "createdAt"));
        assertFieldNames(reviewJson.get("reviewer"), Set.of("id", "username", "displayName"));

        JsonNode timelineJson = toJson(new TimelineItemDto(
            NOW, TimelineItemKind.FLAG_CREATED, ID_1, "Overlay observed", Severity.HIGH, Map.of("score", 60)));
        assertFieldNames(timelineJson, Set.of("at", "kind", "ref", "label", "severity", "payload"));

        JsonNode pagedJson = toJson(new PagedResponse<>(List.of(), 0, 20, 0));
        assertFieldNames(pagedJson, Set.of("items", "page", "size", "total"));

        JsonNode wsJson = toJson(new WsEventEnvelope(WsEventType.FLAG_CREATED, ID_3, NOW, flagDto, null));
        assertFieldNames(wsJson, Set.of("type", "examId", "at", "flag", "session"));

        JsonNode errorJson = toJson(ApiError.of(
            400, ErrorCode.VALIDATION_FAILED, "Validation failed",
            List.of(new ApiError.FieldIssue("title", "must not be blank"))));
        assertFieldNames(errorJson, Set.of("status", "code", "message", "details", "timestamp"));
        assertFieldNames(errorJson.get("details").get(0), Set.of("field", "issue"));
        assertThat(errorJson.get("timestamp").isTextual()).isTrue();
    }

    private JsonNode toJson(Object value) throws Exception {
        return objectMapper.readTree(objectMapper.writeValueAsString(value));
    }

    private static void assertFieldNames(JsonNode node, Set<String> expectedFields) {
        assertThat(node.fieldNames()).toIterable().containsExactlyInAnyOrderElementsOf(expectedFields);
    }
}
