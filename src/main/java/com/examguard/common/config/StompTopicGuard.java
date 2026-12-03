package com.examguard.common.config;

import org.springframework.messaging.simp.stomp.StompHeaderAccessor;

/**
 * Extension hook for the PROCTOR module to customize STOMP frame authorization
 * without modifying com.examguard.common.
 */
public interface StompTopicGuard {

    void authorize(StompHeaderAccessor accessor);
}
