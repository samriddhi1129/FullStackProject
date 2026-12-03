package com.examguard.proctor.service;

import com.examguard.common.dto.TimelineItemDto;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface TimelineService {

    List<TimelineItemDto> getSessionTimeline(UUID sessionId, Instant from, Instant to, boolean includeBenign);
}
