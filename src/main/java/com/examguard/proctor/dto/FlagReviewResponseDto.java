package com.examguard.proctor.dto;

import com.examguard.common.dto.FlagDto;
import com.examguard.common.dto.ReviewDto;

public record FlagReviewResponseDto(
    FlagDto flag,
    ReviewDto review
) {
}
