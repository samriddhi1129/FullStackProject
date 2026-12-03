package com.examguard.common.config;

import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.domain.Role;
import com.examguard.common.security.AccessGuard;
import com.examguard.common.security.AppUserDetails;
import java.security.Principal;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component
public class TopicAuthInterceptor implements ChannelInterceptor {

    private static final Pattern EXAM_TOPIC_PATTERN = Pattern.compile("^/topic/exams/([0-9a-fA-F-]{36})(/.*)?$");

    private final AccessGuard accessGuard;
    private final ObjectProvider<StompTopicGuard> customGuardProvider;

    public TopicAuthInterceptor(
        AccessGuard accessGuard,
        ObjectProvider<StompTopicGuard> customGuardProvider
    ) {
        this.accessGuard = accessGuard;
        this.customGuardProvider = customGuardProvider;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        StompTopicGuard customGuard = customGuardProvider.getIfAvailable();
        if (customGuard != null) {
            customGuard.authorize(accessor);
            return message;
        }

        authorizeDefault(accessor);
        return message;
    }

    private void authorizeDefault(StompHeaderAccessor accessor) {
        StompCommand command = accessor.getCommand();
        String destination = accessor.getDestination();

        if (StompCommand.SEND.equals(command) && destination != null && destination.startsWith("/topic")) {
            throw new AccessDeniedException("Direct client SEND to /topic is not permitted");
        }

        if (StompCommand.SUBSCRIBE.equals(command)) {
            if (destination == null) {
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
                    throw new AccessDeniedException("Unknown or unauthorized topic: " + destination);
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
