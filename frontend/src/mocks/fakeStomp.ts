import type {
  ExamDto,
  FlagDto,
  FlagStatus,
  ReviewDto,
  SessionSummaryDto,
  WsEventEnvelope,
} from '../api/types';

export type WsConnectionStatus = 'disconnected' | 'connecting' | 'connected' | 'reconnecting' | 'error';

export type WsEventHandler = (event: WsEventEnvelope) => void;

class FakeStompBus {
  private listeners = new Map<string, Set<WsEventHandler>>();
  private statusListeners = new Set<(status: WsConnectionStatus) => void>();
  private status: WsConnectionStatus = 'disconnected';
  private demoTimer: number | null = null;

  subscribe(topic: string, handler: WsEventHandler): () => void {
    let set = this.listeners.get(topic);
    if (!set) {
      set = new Set();
      this.listeners.set(topic, set);
    }
    set.add(handler);
    return () => {
      set?.delete(handler);
    };
  }

  onStatusChange(handler: (status: WsConnectionStatus) => void): () => void {
    this.statusListeners.add(handler);
    handler(this.status);
    return () => {
      this.statusListeners.delete(handler);
    };
  }

  setStatus(next: WsConnectionStatus): void {
    this.status = next;
    for (const listener of this.statusListeners) {
      listener(next);
    }
  }

  publish(topic: string, envelope: WsEventEnvelope): void {
    const handlers = this.listeners.get(topic);
    if (!handlers) return;
    for (const handler of handlers) {
      handler(envelope);
    }
  }

  startDemoFeed(
    examId: string,
    getNextEvent: () => { flag?: FlagDto; session?: SessionSummaryDto; reviews?: ReviewDto[] } | null,
    intervalMs = 7000,
  ): () => void {
    this.setStatus('connected');
    if (this.demoTimer !== null) {
      window.clearInterval(this.demoTimer);
    }
    this.demoTimer = window.setInterval(() => {
      const next = getNextEvent();
      if (!next) return;
      const at = new Date().toISOString();
      if (next.flag) {
        const envelope: WsEventEnvelope = {
          type: 'FLAG_CREATED',
          examId,
          at,
          flag: next.flag,
        };
        this.publish(`/topic/exams/${examId}/flags`, envelope);
      }
      if (next.session) {
        const envelope: WsEventEnvelope = {
          type: 'SESSION_UPDATED',
          examId,
          at,
          session: next.session,
        };
        this.publish(`/topic/exams/${examId}/sessions`, envelope);
      }
    }, intervalMs);

    return () => {
      if (this.demoTimer !== null) {
        window.clearInterval(this.demoTimer);
        this.demoTimer = null;
      }
      this.setStatus('disconnected');
    };
  }

  emitFlagEvent(
    type: 'FLAG_CREATED' | 'FLAG_UPDATED' | 'FLAG_REVIEWED',
    examId: string,
    flag: FlagDto,
  ): void {
    this.publish(`/topic/exams/${examId}/flags`, {
      type,
      examId,
      at: new Date().toISOString(),
      flag,
    });
  }

  emitSessionEvent(examId: string, session: SessionSummaryDto): void {
    this.publish(`/topic/exams/${examId}/sessions`, {
      type: 'SESSION_UPDATED',
      examId,
      at: new Date().toISOString(),
      session,
    });
  }
}

export const fakeStompBus = new FakeStompBus();

export function createMockFlagEvent(
  examId: string,
  exam: ExamDto,
  candidate: { id: string; username: string; displayName: string },
  sessionId: string,
  status: FlagStatus = 'OPEN',
): FlagDto {
  const now = new Date().toISOString();
  const id = crypto.randomUUID();
  return {
    id,
    sessionId,
    examId,
    candidate,
    ruleId: 'R1_OVERLAY',
    severity: 'HIGH',
    score: 75,
    status,
    title: `Fixed translucent overlay observed (${exam.title})`,
    summary: 'Full-viewport fixed non-interactive element appeared above exam content.',
    advisory: true,
    firstSignalAt: now,
    lastSignalAt: now,
    signalCount: 1,
    createdAt: now,
    updatedAt: now,
  };
}
