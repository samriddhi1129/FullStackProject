package com.examguard.proctor.service;

import com.examguard.common.dto.ReviewDto;
import com.examguard.proctor.dto.AddFlagNoteRequest;
import com.examguard.proctor.dto.FlagDetailDto;
import com.examguard.proctor.dto.FlagReviewResponseDto;
import com.examguard.proctor.dto.ReviewFlagRequest;
import java.util.List;
import java.util.UUID;

public interface FlagReviewService {

    FlagDetailDto getFlagDetail(UUID flagId);

    FlagReviewResponseDto reviewFlag(UUID flagId, ReviewFlagRequest request);

    ReviewDto addNote(UUID flagId, AddFlagNoteRequest request);

    List<ReviewDto> listReviews(UUID flagId);
}
