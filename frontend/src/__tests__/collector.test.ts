import { http, HttpResponse } from 'msw';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { SignalBatchRequest } from '../api/types';
import {
  buildShortSelector,
  computeCoveragePct,
  ExamCollector,
  extractAllowedAttrs,
} from '../collector/ExamCollector';
import { mockDb } from '../mocks/db';
import { server } from '../mocks/server';

function setupActiveSession(): { sessionId: string; examRoot: HTMLDivElement } {
  const cand = mockDb.users.find((u) => u.username === 'candidate1')!;
  mockDb.currentUserId = cand.id;
  const sessionId = '88888888-8888-8888-8888-888888888888';
  mockDb.sessions.push({
    id: sessionId,
    examId: mockDb.exams[0].id,
    candidateId: cand.id,
    status: 'ACTIVE',
    noticeAckedAt: new Date().toISOString(),
    startedAt: new Date().toISOString(),
    endedAt: null,
    lastSignalAt: null,
    riskScore: 0,
    signalCount: 0,
    flagCount: 0,
    nextExpectedSeq: 1,
    processedBatchIds: new Set(),
  });

  const examRoot = document.createElement('div');
  examRoot.id = 'exam-root';
  document.body.appendChild(examRoot);
  return { sessionId, examRoot };
}

describe('ExamCollector (M3)', () => {
  afterEach(() => {
    vi.useRealTimers();
    document.body.innerHTML = '';
  });

  it('computes short selector, coveragePct clamped 0-100, and allowed attributes only', () => {
    const root = document.createElement('div');
    root.id = 'exam-root';
    const child = document.createElement('div');
    child.className = 'card overlay extra';
    child.setAttribute('data-exam-ui', 'toast');
    child.setAttribute('data-secret', 'ignore-me');
    root.appendChild(child);

    expect(buildShortSelector(child, root)).toBe('div#exam-root > div.card.overlay');
    expect(extractAllowedAttrs(child)).toEqual({ 'data-exam-ui': 'toast' });
    expect(computeCoveragePct({ left: -50, top: 0, right: 2000, bottom: 1000, width: 2050, height: 1000 }, 1280, 720)).toBe(100);
    expect(computeCoveragePct({ left: 0, top: 0, right: 640, bottom: 720, width: 640, height: 720 }, 1280, 720)).toBe(50);
  });

  it('batches mutations within 50ms debounce, ignores non-protected attr changes, and never sends text content', async () => {
    const { sessionId, examRoot } = setupActiveSession();
    const sentBatches: SignalBatchRequest[] = [];

    const collector = new ExamCollector({
      sessionId,
      examRoot,
      flushIntervalMs: 60_000,
      onBatchSent: (_res, batch) => sentBatches.push(batch),
    });
    collector.start();

    const protectedNode = document.createElement('div');
    protectedNode.setAttribute('data-exam-protected', 'true');
    examRoot.appendChild(protectedNode);

    const unprotectedNode = document.createElement('div');
    unprotectedNode.textContent = 'Sensitive exam text must never be sent';
    unprotectedNode.style.position = 'fixed';
    unprotectedNode.style.zIndex = '2147483647';
    unprotectedNode.style.width = '100vw';
    unprotectedNode.style.height = '100vh';
    examRoot.appendChild(unprotectedNode);

    // Wait > 50ms for MutationObserver + debounce
    await new Promise((r) => setTimeout(r, 120));

    // Change attribute on unprotected vs protected
    unprotectedNode.setAttribute('style', 'color: red');
    protectedNode.style.display = 'none';
    await new Promise((r) => setTimeout(r, 30));

    await collector.flush();
    collector.stop(false);

    expect(sentBatches.length).toBe(1);
    const signals = sentBatches[0].signals;
    expect(signals.map((s) => s.seq)).toEqual([1, 2, 3]);

    const addedUnprotected = signals.find(
      (s) => s.type === 'DOM_ELEMENT_ADDED' && s.payload.zIndex === 2147483647,
    );
    expect(addedUnprotected).toBeDefined();
    expect(addedUnprotected!.payload.textLen).toBe('Sensitive exam text must never be sent'.length);
    expect(JSON.stringify(addedUnprotected)).not.toContain('Sensitive exam text must never be sent');

    const attrChanges = signals.filter((s) => s.type === 'DOM_ATTR_CHANGED');
    expect(attrChanges).toHaveLength(1);
    expect(attrChanges[0].payload.protectedTarget).toBe(true);
  });

  it('retries failed batch with the SAME batchId and stops on 409 SESSION_CLOSED', async () => {
    const { sessionId, examRoot } = setupActiveSession();
    const seenBatchIds: string[] = [];
    let attempt = 0;

    server.use(
      http.post('/api/sessions/:id/signals', async ({ request }) => {
        attempt += 1;
        const body = (await request.json()) as SignalBatchRequest;
        seenBatchIds.push(body.batchId);
        if (attempt === 1) {
          return HttpResponse.json({ status: 503, code: 'TEMP', message: 'Retry' }, { status: 503 });
        }
        if (attempt === 2) {
          return HttpResponse.json({ accepted: body.signals.length, duplicate: false, nextExpectedSeq: 2 }, { status: 202 });
        }
        return HttpResponse.json({ status: 409, code: 'SESSION_CLOSED', message: 'Closed' }, { status: 409 });
      }),
    );

    vi.useFakeTimers();
    const fatalErrors: string[] = [];
    const collector = new ExamCollector({
      sessionId,
      examRoot,
      flushIntervalMs: 60_000,
      onFatalError: (err) => fatalErrors.push(err.code),
    });
    collector.start();

    collector.emit('FULLSCREEN_EXIT', {});
    await collector.flush();
    expect(seenBatchIds).toHaveLength(1);

    await vi.advanceTimersByTimeAsync(1100);
    expect(seenBatchIds).toHaveLength(2);
    expect(seenBatchIds[0]).toBe(seenBatchIds[1]);

    collector.emit('FULLSCREEN_EXIT', {});
    await collector.flush();
    expect(fatalErrors).toEqual(['SESSION_CLOSED']);
    expect(collector.getStats().stopped).toBe(true);
  });

  it('honors 429 Retry-After header and stops on 403 NOTICE_NOT_ACKNOWLEDGED', async () => {
    const { sessionId, examRoot } = setupActiveSession();
    const seenBatchIds: string[] = [];
    let attempt = 0;

    server.use(
      http.post('/api/sessions/:id/signals', async ({ request }) => {
        attempt += 1;
        const body = (await request.json()) as SignalBatchRequest;
        seenBatchIds.push(body.batchId);
        if (attempt === 1) {
          return HttpResponse.json(
            { status: 429, code: 'RATE_LIMITED', message: 'Slow down' },
            { status: 429, headers: { 'Retry-After': '2' } },
          );
        }
        if (attempt === 2) {
          return HttpResponse.json({ accepted: 1, duplicate: false, nextExpectedSeq: 2 }, { status: 202 });
        }
        return HttpResponse.json(
          { status: 403, code: 'NOTICE_NOT_ACKNOWLEDGED', message: 'Notice ack required' },
          { status: 403 },
        );
      }),
    );

    vi.useFakeTimers();
    const fatalErrors: string[] = [];
    const collector = new ExamCollector({
      sessionId,
      examRoot,
      flushIntervalMs: 60_000,
      onFatalError: (err) => fatalErrors.push(err.code),
    });
    collector.start();

    collector.emit('WINDOW_BLUR', {});
    await collector.flush();
    expect(seenBatchIds).toHaveLength(1);

    // At 1500ms (< 2s Retry-After), should NOT have retried yet
    await vi.advanceTimersByTimeAsync(1500);
    expect(seenBatchIds).toHaveLength(1);

    // After 2s total, retries with same batchId
    await vi.advanceTimersByTimeAsync(600);
    expect(seenBatchIds).toHaveLength(2);
    expect(seenBatchIds[0]).toBe(seenBatchIds[1]);

    // Next batch hits 403 NOTICE_NOT_ACKNOWLEDGED -> stops collector
    collector.emit('WINDOW_FOCUS', { blurredForMs: 500 });
    await collector.flush();
    expect(fatalErrors).toEqual(['NOTICE_NOT_ACKNOWLEDGED']);
    expect(collector.getStats().stopped).toBe(true);
  });
});
