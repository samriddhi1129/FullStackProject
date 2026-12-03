package com.examguard.candidate.controller;

import com.examguard.candidate.dto.SignalBatchRequest;
import com.examguard.candidate.dto.SignalBatchResponse;
import com.examguard.candidate.service.SignalIngestService;
import com.examguard.common.security.CurrentUser;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sessions")
@PreAuthorize("hasRole('CANDIDATE')")
public class SignalIngestController {

    private final SignalIngestService signalIngestService;

    public SignalIngestController(SignalIngestService signalIngestService) {
        this.signalIngestService = signalIngestService;
    }

    @PostMapping("/{id}/signals")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public SignalBatchResponse ingestSignals(
        @PathVariable UUID id,
        @Valid @RequestBody SignalBatchRequest request
    ) {
        return signalIngestService.ingestBatch(id, CurrentUser.id(), request);
    }
}
