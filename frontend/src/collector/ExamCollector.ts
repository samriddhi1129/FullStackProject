import type { SignalBatchRequest, SignalBatchResponse, SignalEventInput, SignalType } from '../api/types';

export interface CollectorFatalError {
  status: number;
  code: string;
  message: string;
}

export interface CollectorStats {
  queuedCount: number;
  sentCount: number;
  lastFlushAt: string | null;
  lastError: string | null;
  stopped: boolean;
}

export interface ExamCollectorOptions {
  sessionId: string;
  examRoot: HTMLElement;
  flushIntervalMs?: number;
  batchFlushThreshold?: number;
  mutationDebounceMs?: number;
  maxMutationsPerTick?: number;
  maxQueueSize?: number;
  maxRetries?: number;
  initialSeq?: number;
  onStats?: (stats: CollectorStats) => void;
  onFatalError?: (err: CollectorFatalError) => void;
  onBatchSent?: (res: SignalBatchResponse, batch: SignalBatchRequest) => void;
}

const ALLOWED_ATTRS = ['data-exam-ui', 'data-exam-protected', 'role', 'aria-hidden'] as const;
const MUTATION_ATTR_FILTER = ['style', 'class', 'hidden'];

function clamp(n: number, min: number, max: number): number {
  return Math.max(min, Math.min(max, n));
}

export function buildShortSelector(el: Element, root?: Element | null): string {
  const parts: string[] = [];
  let cur: Element | null = el;
  let depth = 0;

  while (cur && depth < 5) {
    let part = cur.tagName.toLowerCase();
    if (cur.id) {
      part += `#${cur.id}`;
      parts.unshift(part);
      break;
    }
    const cls = Array.from(cur.classList).slice(0, 2);
    if (cls.length > 0) {
      part += `.${cls.join('.')}`;
    }
    parts.unshift(part);
    if (root && cur === root) break;
    cur = cur.parentElement;
    depth += 1;
  }

  return parts.join(' > ');
}

export function computeCoveragePct(
  rect: { left: number; top: number; right: number; bottom: number; width: number; height: number },
  viewportW: number,
  viewportH: number,
): number {
  if (viewportW <= 0 || viewportH <= 0) return 0;
  const xOverlap = Math.max(0, Math.min(rect.right, viewportW) - Math.max(rect.left, 0));
  const yOverlap = Math.max(0, Math.min(rect.bottom, viewportH) - Math.max(rect.top, 0));
  const intersectionArea = xOverlap * yOverlap;
  const viewportArea = viewportW * viewportH;
  return Number(clamp((intersectionArea / viewportArea) * 100, 0, 100).toFixed(2));
}

export function extractAllowedAttrs(el: Element): Record<string, string> {
  const attrs: Record<string, string> = {};
  for (const name of ALLOWED_ATTRS) {
    const val = el.getAttribute(name);
    if (val !== null) {
      attrs[name] = val;
    }
  }
  return attrs;
}

function isCrossOriginSrc(src: string): boolean {
  if (!src || src === 'about:blank') return true;
  try {
    const parsed = new URL(src, window.location.href);
    return parsed.origin !== window.location.origin;
  } catch {
    return true;
  }
}

function parseDimensionFallback(raw: string, viewportSize: number): number {
  if (!raw) return 0;
  const val = Number.parseFloat(raw);
  if (!Number.isFinite(val)) return 0;
  if (raw.endsWith('vw') || raw.endsWith('vh')) {
    return (val / 100) * viewportSize;
  }
  return val;
}

export function extractAddedElementPayload(el: Element, examRoot: Element): Record<string, unknown> {
  const style = window.getComputedStyle(el);
  const rect = el.getBoundingClientRect();
  const viewportW = window.innerWidth || document.documentElement.clientWidth || 1280;
  const viewportH = window.innerHeight || document.documentElement.clientHeight || 720;

  const parsedZ = Number.parseInt(style.zIndex, 10);
  const parsedOpacity = Number.parseFloat(style.opacity);

  const inlineStyle = el instanceof HTMLElement ? el.style : null;
  const w = Math.round(rect.width || parseDimensionFallback(inlineStyle?.width || style.width, viewportW));
  const h = Math.round(rect.height || parseDimensionFallback(inlineStyle?.height || style.height, viewportH));
  const left = Math.round(rect.left || parseDimensionFallback(inlineStyle?.left || style.left, viewportW));
  const top = Math.round(rect.top || parseDimensionFallback(inlineStyle?.top || style.top, viewportH));

  const coveragePct = computeCoveragePct(
    { left, top, right: left + w, bottom: top + h, width: w, height: h },
    viewportW,
    viewportH,
  );

  return {
    tag: el.tagName.toLowerCase(),
    selector: buildShortSelector(el, examRoot),
    id: el.id || '',
    classes: Array.from(el.classList).slice(0, 5),
    position: style.position || 'static',
    zIndex: Number.isFinite(parsedZ) ? parsedZ : 0,
    opacity: Number.isFinite(parsedOpacity) ? parsedOpacity : 1,
    pointerEvents: style.pointerEvents || 'auto',
    coveragePct,
    rect: { x: left, y: top, w, h },
    textLen: (el.textContent ?? '').length,
    attrs: extractAllowedAttrs(el),
    allowlisted: el.closest('[data-exam-ui]') !== null,
  };
}

interface PendingBatch {
  batchId: string;
  signals: SignalEventInput[];
  attempt: number;
}

export class ExamCollector {
  private readonly opts: Required<
    Pick<
      ExamCollectorOptions,
      | 'sessionId'
      | 'examRoot'
      | 'flushIntervalMs'
      | 'batchFlushThreshold'
      | 'mutationDebounceMs'
      | 'maxMutationsPerTick'
      | 'maxQueueSize'
      | 'maxRetries'
    >
  > &
    Pick<ExamCollectorOptions, 'onStats' | 'onFatalError' | 'onBatchSent'>;

  private seq: number;
  private queue: SignalEventInput[] = [];
  private inFlightBatch: PendingBatch | null = null;
  private pendingAddedNodes: Element[] = [];
  private mutationDebounceTimer: number | null = null;
  private flushIntervalTimer: number | null = null;
  private retryTimer: number | null = null;
  private observer: MutationObserver | null = null;
  private started = false;
  private stopped = false;
  private flushing = false;
  private hiddenAtMs: number | null = null;
  private blurredAtMs: number | null = null;
  private wasFullscreen = false;
  private sentCount = 0;
  private lastFlushAt: string | null = null;
  private lastError: string | null = null;

  constructor(options: ExamCollectorOptions) {
    this.opts = {
      sessionId: options.sessionId,
      examRoot: options.examRoot,
      flushIntervalMs: options.flushIntervalMs ?? 2000,
      batchFlushThreshold: options.batchFlushThreshold ?? 20,
      mutationDebounceMs: options.mutationDebounceMs ?? 50,
      maxMutationsPerTick: options.maxMutationsPerTick ?? 50,
      maxQueueSize: options.maxQueueSize ?? 500,
      maxRetries: options.maxRetries ?? 5,
      onStats: options.onStats,
      onFatalError: options.onFatalError,
      onBatchSent: options.onBatchSent,
    };
    this.seq = options.initialSeq ?? 1;
  }

  start(): void {
    if (this.started || this.stopped) return;
    this.started = true;
    this.wasFullscreen = Boolean(document.fullscreenElement);

    document.addEventListener('visibilitychange', this.handleVisibilityChange);
    window.addEventListener('blur', this.handleWindowBlur);
    window.addEventListener('focus', this.handleWindowFocus);
    document.addEventListener('fullscreenchange', this.handleFullscreenChange);
    window.addEventListener('pagehide', this.handlePageHide);

    this.observer = new MutationObserver(this.handleMutations);
    this.observer.observe(this.opts.examRoot, {
      childList: true,
      attributes: true,
      subtree: true,
      attributeFilter: MUTATION_ATTR_FILTER,
    });

    this.flushIntervalTimer = window.setInterval(() => {
      void this.flush();
    }, this.opts.flushIntervalMs);

    this.emitStats();
  }

  stop(useFinalBeacon = false): void {
    if (this.stopped) return;
    this.drainPendingMutations();
    if (this.queue.length > 0 || this.inFlightBatch) {
      if (useFinalBeacon) {
        this.flushFinalBeacon();
      } else {
        void this.flush();
      }
    }
    this.teardown();
  }

  private teardown(): void {
    this.stopped = true;
    this.started = false;

    document.removeEventListener('visibilitychange', this.handleVisibilityChange);
    window.removeEventListener('blur', this.handleWindowBlur);
    window.removeEventListener('focus', this.handleWindowFocus);
    document.removeEventListener('fullscreenchange', this.handleFullscreenChange);
    window.removeEventListener('pagehide', this.handlePageHide);

    this.observer?.disconnect();
    this.observer = null;

    if (this.mutationDebounceTimer !== null) {
      window.clearTimeout(this.mutationDebounceTimer);
      this.mutationDebounceTimer = null;
    }
    if (this.flushIntervalTimer !== null) {
      window.clearInterval(this.flushIntervalTimer);
      this.flushIntervalTimer = null;
    }
    if (this.retryTimer !== null) {
      window.clearTimeout(this.retryTimer);
      this.retryTimer = null;
    }
    this.emitStats();
  }

  emit(type: SignalType, payload: Record<string, unknown> = {}): void {
    if (this.stopped) return;
    const item: SignalEventInput = {
      type,
      clientTime: new Date().toISOString(),
      seq: this.seq++,
      payload,
    };

    if (this.queue.length >= this.opts.maxQueueSize) {
      this.queue.shift();
    }
    this.queue.push(item);
    this.emitStats();

    if (this.queue.length >= this.opts.batchFlushThreshold) {
      void this.flush();
    }
  }

  getStats(): CollectorStats {
    return {
      queuedCount: this.queue.length + (this.inFlightBatch?.signals.length ?? 0),
      sentCount: this.sentCount,
      lastFlushAt: this.lastFlushAt,
      lastError: this.lastError,
      stopped: this.stopped,
    };
  }

  private emitStats(): void {
    this.opts.onStats?.(this.getStats());
  }

  private handleVisibilityChange = (): void => {
    if (document.visibilityState === 'hidden') {
      this.hiddenAtMs = Date.now();
      this.emit('VISIBILITY_HIDDEN', { visibilityState: 'hidden' });
      this.drainPendingMutations();
      void this.flush();
    } else if (document.visibilityState === 'visible') {
      const hiddenForMs = this.hiddenAtMs !== null ? Date.now() - this.hiddenAtMs : 0;
      this.hiddenAtMs = null;
      this.emit('VISIBILITY_VISIBLE', { visibilityState: 'visible', hiddenForMs });
    }
  };

  private handleWindowBlur = (): void => {
    this.blurredAtMs = Date.now();
    this.emit('WINDOW_BLUR', {});
  };

  private handleWindowFocus = (): void => {
    const blurredForMs = this.blurredAtMs !== null ? Date.now() - this.blurredAtMs : 0;
    this.blurredAtMs = null;
    this.emit('WINDOW_FOCUS', { blurredForMs });
  };

  private handleFullscreenChange = (): void => {
    const isFullscreen = Boolean(document.fullscreenElement);
    if (this.wasFullscreen && !isFullscreen) {
      this.emit('FULLSCREEN_EXIT', {});
    }
    this.wasFullscreen = isFullscreen;
  };

  private handlePageHide = (): void => {
    this.drainPendingMutations();
    this.flushFinalBeacon();
  };

  private handleMutations = (mutations: MutationRecord[]): void => {
    if (this.stopped) return;

    for (const m of mutations) {
      if (m.type === 'attributes') {
        const target = m.target;
        if (target instanceof Element && target.hasAttribute('data-exam-protected')) {
          const attrName = m.attributeName ?? 'style';
          this.emit('DOM_ATTR_CHANGED', {
            selector: buildShortSelector(target, this.opts.examRoot),
            attribute: attrName,
            oldValue: m.oldValue ?? '',
            newValue: target.getAttribute(attrName) ?? '',
            protectedTarget: true,
          });
        }
        continue;
      }

      if (m.type === 'childList') {
        m.addedNodes.forEach((node) => {
          if (node instanceof Element) {
            if (node.closest('[data-exam-portal]')) return;
            this.pendingAddedNodes.push(node);
          }
        });

        m.removedNodes.forEach((node) => {
          if (node instanceof Element) {
            if (node.closest('[data-exam-ui]')) return;
            this.emit('DOM_ELEMENT_REMOVED', {
              selector: buildShortSelector(node, this.opts.examRoot),
              tag: node.tagName.toLowerCase(),
            });
          }
        });
      }
    }

    if (this.pendingAddedNodes.length > 0 && this.mutationDebounceTimer === null) {
      this.mutationDebounceTimer = window.setTimeout(() => {
        this.mutationDebounceTimer = null;
        this.drainPendingMutations();
      }, this.opts.mutationDebounceMs);
    }
  };

  private drainPendingMutations(): void {
    if (this.pendingAddedNodes.length === 0) return;
    const nodes = this.pendingAddedNodes.splice(0, this.opts.maxMutationsPerTick);
    this.pendingAddedNodes = [];

    const seen = new Set<Element>();
    for (const el of nodes) {
      if (seen.has(el)) continue;
      seen.add(el);

      if (el.tagName.toLowerCase() === 'iframe') {
        const payload = extractAddedElementPayload(el, this.opts.examRoot);
        const src = el.getAttribute('src') ?? '';
        this.emit('IFRAME_ADDED', {
          src: src || 'about:blank',
          selector: payload.selector,
          crossOrigin: isCrossOriginSrc(src),
          coveragePct: payload.coveragePct,
        });
      } else {
        this.emit('DOM_ELEMENT_ADDED', extractAddedElementPayload(el, this.opts.examRoot));

        const iframes = el.querySelectorAll('iframe');
        iframes.forEach((iframeEl) => {
          if (seen.has(iframeEl)) return;
          seen.add(iframeEl);
          const iframePayload = extractAddedElementPayload(iframeEl, this.opts.examRoot);
          const src = iframeEl.getAttribute('src') ?? '';
          this.emit('IFRAME_ADDED', {
            src: src || 'about:blank',
            selector: iframePayload.selector,
            crossOrigin: isCrossOriginSrc(src),
            coveragePct: iframePayload.coveragePct,
          });
        });
      }
    }
  }

  private flushFinalBeacon(): void {
    const signals = this.inFlightBatch
      ? this.inFlightBatch.signals
      : this.queue.splice(0, 100);
    if (signals.length === 0) return;

    const batch: SignalBatchRequest = {
      batchId: this.inFlightBatch?.batchId ?? crypto.randomUUID(),
      clientSentAt: new Date().toISOString(),
      signals,
    };

    const url = `/api/sessions/${this.opts.sessionId}/signals`;
    if (typeof navigator !== 'undefined' && typeof navigator.sendBeacon === 'function') {
      const blob = new Blob([JSON.stringify(batch)], { type: 'application/json' });
      navigator.sendBeacon(url, blob);
    }
  }

  async flush(): Promise<void> {
    if (this.stopped || this.flushing) return;
    if (!this.inFlightBatch && this.queue.length === 0) return;

    this.flushing = true;
    try {
      if (!this.inFlightBatch) {
        const signals = this.queue.splice(0, 100);
        this.inFlightBatch = {
          batchId: crypto.randomUUID(),
          signals,
          attempt: 0,
        };
      }

      const payload: SignalBatchRequest = {
        batchId: this.inFlightBatch.batchId,
        clientSentAt: new Date().toISOString(),
        signals: this.inFlightBatch.signals,
      };

      const res = await fetch(`/api/sessions/${this.opts.sessionId}/signals`, {
        method: 'POST',
        credentials: 'include',
        keepalive: true,
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      });

      if (res.ok) {
        const data = (await res.json()) as SignalBatchResponse;
        this.sentCount += this.inFlightBatch.signals.length;
        this.lastFlushAt = new Date().toISOString();
        this.lastError = null;
        this.opts.onBatchSent?.(data, payload);
        this.inFlightBatch = null;
        this.emitStats();
        return;
      }

      let code = 'API_ERROR';
      let message = `Signal ingest failed (${res.status})`;
      try {
        const errBody = (await res.json()) as { code?: string; message?: string };
        code = errBody.code ?? code;
        message = errBody.message ?? message;
      } catch {
        // ignore parse errors
      }

      if (
        (res.status === 403 && code === 'NOTICE_NOT_ACKNOWLEDGED') ||
        (res.status === 409 && code === 'SESSION_CLOSED')
      ) {
        this.lastError = message;
        this.inFlightBatch = null;
        this.teardown();
        this.opts.onFatalError?.({ status: res.status, code, message });
        return;
      }

      const retryAfterRaw = res.headers.get('Retry-After');
      const retryAfterSec = retryAfterRaw ? Number(retryAfterRaw) : NaN;
      this.scheduleRetry(
        message,
        res.status === 429 && Number.isFinite(retryAfterSec) ? retryAfterSec * 1000 : undefined,
      );
    } catch (err) {
      const message = err instanceof Error ? err.message : 'Network error sending signals';
      this.scheduleRetry(message);
    } finally {
      this.flushing = false;
    }
  }

  private scheduleRetry(message: string, explicitDelayMs?: number): void {
    if (!this.inFlightBatch) return;
    this.inFlightBatch.attempt += 1;
    this.lastError = message;

    if (this.inFlightBatch.attempt > this.opts.maxRetries) {
      this.inFlightBatch = null;
      this.emitStats();
      return;
    }

    const delayMs = explicitDelayMs ?? 1000 * 2 ** (this.inFlightBatch.attempt - 1);
    this.emitStats();

    if (this.retryTimer !== null) {
      window.clearTimeout(this.retryTimer);
    }
    this.retryTimer = window.setTimeout(() => {
      this.retryTimer = null;
      void this.flush();
    }, delayMs);
  }
}
