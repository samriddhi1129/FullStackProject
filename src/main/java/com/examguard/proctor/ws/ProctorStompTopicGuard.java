package com.examguard.proctor.ws;

import com.examguard.common.config.StompTopicGuard;
import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.domain.Role;
import com.examguard.common.security.AccessGuard;
import com.examguard.common.security.AppUserDetails;
import java.security.Principal;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/**
 * Enforces exam-assignment authorization on STOMP SUBSCRIBE frames and blocks client SENDs to /topic/**.
 */
@Component
public class ProctorStompTopicGuard implements StompTopicGuard {

    private static final Pattern EXAM_TOPIC_PATTERN =
        Pattern.compile("^/topic/exams/([0-9a-fA-F-]{36})(/.*)?$");

    private final AccessGuard accessGuard;

    public ProctorStompTopicGuard(AccessGuard accessGuard) {
        this.accessGuard = accessGuard;
    }

    @Override
    public void authorize(StompHeaderAccessor accessor) {
        StompCommand command = accessor.getCommand();
        String destination = accessor.getDestination();

        if (StompCommand.SEND.equals(command)
            && destination != null
            && ("/topic".equals(destination) || destination.startsWith("/topic/"))) {
            throw new AccessDeniedException("Direct client SEND to /topic is not permitted");
        }

        if (StompCommand.SUBSCRIBE.equals(command)) {
            if (destination == null || destination.isBlank()) {
                throw new AccessDeniedException("Subscription destination is required");
            }
            AppUserDetails user = extractUser(accessor.getUser());
            if (user == null) {
                throw new AccessDeniedException("Authentication required for WebSocket subscription");
            }
            if (user.getRole() == Role.CANDIDATE) {
                throw new AccessDeniedException("Candidates cannot subscribe to proctor topics");
            }

            Matcher matcher = EXAM_TOPIC_PATTERN.matcher(destination);
            if (!matcher.matches()) {
                if (user.getRole() != Role.ADMIN) {
                    throw new AccessDeniedException("Unauthorized topic: " + destination);
                }
                return;
            }

            UUID examId = UUID.fromString(matcher.group(1));
            accessGuard.assertAssigned(user.getId(), examId, AssignmentRole.PROCTOR);
        }
    }

    private static AppUserDetails extractUser(Principal principal) {
        if (principal instanceof Authentication auth && auth.getPrincipal() instanceof AppUserDetails details) {
            return details;
        }
        return null;
    }
}
