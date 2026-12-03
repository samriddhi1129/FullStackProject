import { Client } from '@stomp/stompjs';
import { WsEventEnvelopeSchema } from '../api/schemas';
import type { WsEventEnvelope } from '../api/types';
import { createMockFlagEvent, fakeStompBus, type WsConnectionStatus } from '../mocks/fakeStomp';
import { mockDb } from '../mocks/db';

const USE_MOCKS = import.meta.env.VITE_USE_MOCKS === 'true' || import.meta.env.MODE === 'test';

export interface ExamTopicSubscription {
  disconnect: () => void;
}

export function subscribeToExamTopics(
  examId: string,
  options: {
    onEvent: (event: WsEventEnvelope) => void;
    onStatusChange: (status: WsConnectionStatus) => void;
    onReconnect?: () => void;
  },
): ExamTopicSubscription {
  if (USE_MOCKS) {
    options.onStatusChange('connected');
    const unsubStatus = fakeStompBus.onStatusChange(options.onStatusChange);
    const unsubFlags = fakeStompBus.subscribe(`/topic/exams/${examId}/flags`, options.onEvent);
    const unsubSessions = fakeStompBus.subscribe(`/topic/exams/${examId}/sessions`, options.onEvent);

    const stopDemo = fakeStompBus.startDemoFeed(
      examId,
      () => {
        const exam = mockDb.exams.find((e) => e.id === examId);
        const session = mockDb.sessions.find((s) => s.examId === examId && s.status === 'ACTIVE');
        if (!exam || !session) return null;
        const cand = mockDb.userRef(session.candidateId);
        if (!cand) return null;
        const flag = createMockFlagEvent(examId, exam, cand, session.id);
        mockDb.flags.unshift(flag);
        session.flagCount += 1;
        session.riskScore = Math.min(100, session.riskScore + 10);
        return {
          flag,
          session: mockDb.toSessionSummary(session, false),
        };
      },
      12_000,
    );

    return {
      disconnect: () => {
        unsubFlags();
        unsubSessions();
        stopDemo();
        unsubStatus();
      },
    };
  }

  let hasConnectedOnce = false;
  let retryAttempt = 0;

  const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
  const brokerURL = `${protocol}//${window.location.host}/ws`;

  options.onStatusChange('connecting');

  const client = new Client({
    brokerURL,
    reconnectDelay: 2000,
    heartbeatIncoming: 10000,
    heartbeatOutgoing: 10000,
    onConnect: () => {
      const reconnected = hasConnectedOnce;
      hasConnectedOnce = true;
      retryAttempt = 0;
      options.onStatusChange('connected');
      if (reconnected) {
        options.onReconnect?.();
      }

      const handleMessage = (body: string) => {
        try {
          const parsed = WsEventEnvelopeSchema.parse(JSON.parse(body));
          options.onEvent(parsed);
        } catch (err) {
          console.warn('Ignoring invalid STOMP envelope', err);
        }
      };

      client.subscribe(`/topic/exams/${examId}/flags`, (frame) => handleMessage(frame.body));
      client.subscribe(`/topic/exams/${examId}/sessions`, (frame) => handleMessage(frame.body));
    },
    onWebSocketClose: () => {
      retryAttempt += 1;
      client.reconnectDelay = Math.min(30_000, 1000 * 2 ** Math.min(retryAttempt, 5));
      options.onStatusChange(hasConnectedOnce ? 'reconnecting' : 'disconnected');
    },
    onStompError: () => {
      options.onStatusChange('error');
    },
    onWebSocketError: () => {
      options.onStatusChange('error');
    },
  });

  client.activate();

  return {
    disconnect: () => {
      void client.deactivate();
      options.onStatusChange('disconnected');
    },
  };
}
