package com.examguard.proctor.dto;

import java.util.List;

public record WsInfoDto(
    String endpoint,
    String sockjsEndpoint,
    List<String> topics
) {
}
