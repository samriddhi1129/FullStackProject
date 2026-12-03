package com.examguard.proctor.controller;

import com.examguard.common.dto.TimelineItemDto;
import com.examguard.proctor.service.TimelineService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@PreAuthorize("hasAnyRole('PROCTOR', 'ADMIN')")
public class ProctorTimelineController {

    private final TimelineService timelineService;

    public ProctorTimelineController(TimelineService timelineService) {
        this.timelineService = timelineService;
    }

    @GetMapping("/sessions/{sessionId}/timeline")
    public List<TimelineItemDto> getTimeline(
        @PathVariable UUID sessionId,
        @RequestParam(required = false) Instant from,
        @RequestParam(required = false) Instant to,
        @RequestParam(defaultValue = "false") boolean includeBenign
    ) {
        return timelineService.getSessionTimeline(sessionId, from, to, includeBenign);
    }
}
