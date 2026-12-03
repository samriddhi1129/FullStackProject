package com.examguard.proctor.dto;

import com.examguard.common.dto.FlagDto;
import com.examguard.common.dto.ReviewDto;
import com.examguard.common.dto.SignalDto;
import java.util.List;

public record FlagDetailDto(
    FlagDto flag,
    List<SignalDto> evidence,
    List<SignalDto> context,
    List<ReviewDto> reviews
) {
}
