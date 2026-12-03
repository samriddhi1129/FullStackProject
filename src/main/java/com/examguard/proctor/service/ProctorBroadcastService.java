package com.examguard.proctor.service;

import com.examguard.common.event.FlagRaisedEvent;
import com.examguard.common.event.FlagReviewedEvent;
import com.examguard.common.event.SessionChangedEvent;

public interface ProctorBroadcastService {

    void onFlagRaised(FlagRaisedEvent event);

    void onFlagReviewed(FlagReviewedEvent event);

    void onSessionChanged(SessionChangedEvent event);

    int throttleMapSize();

    int evictExpiredThrottleEntries();
}
