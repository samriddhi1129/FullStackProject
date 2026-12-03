import type {
  AssignmentDto,
  AssignmentRole,
  AuditLogItemDto,
  AuthUserDto,
  ExamDto,
  ExamQuestionDto,
  ExamStatus,
  FlagDto,
  FlagStatus,
  LoadTestReportDto,
  ReviewDto,
  Role,
  SessionStatus,
  SessionSummaryDto,
  Severity,
  SignalDto,
  SignalEventInput,
  TimelineItemDto,
} from '../api/types';
import { fakeStompBus } from './fakeStomp';

export interface MockUserRecord extends AuthUserDto {
  password: string;
}

export interface MockSessionRecord {
  id: string;
  examId: string;
  candidateId: string;
  status: SessionStatus;
  noticeAckedAt: string | null;
  startedAt: string | null;
  endedAt: string | null;
  lastSignalAt: string | null;
  riskScore: number;
  signalCount: number;
  flagCount: number;
  nextExpectedSeq: number;
  processedBatchIds: Set<string>;
}

export const DEMO_QUESTIONS: ExamQuestionDto[] = [
  {
    id: 'q1',
    text: 'Which HTTP status code indicates that a request requires user authentication?',
    options: ['200 OK', '401 Unauthorized', '403 Forbidden', '409 Conflict'],
  },
  {
    id: 'q2',
    text: 'Which browser API observes DOM additions and attribute mutations within an element subtree?',
    options: ['IntersectionObserver', 'MutationObserver', 'ResizeObserver', 'PerformanceObserver'],
  },
  {
    id: 'q3',
    text: 'In this monitoring design, what should an automated flag always be treated as?',
    options: [
      'Automatic disqualification',
      'Final proof of misconduct',
      'An advisory review cue for humans',
      'A client-side score',
    ],
  },
  {
    id: 'q4',
    text: 'Which CSS position value fixes an overlay element relative to the browser viewport?',
    options: ['static', 'relative', 'fixed', 'inline'],
  },
  {
    id: 'q5',
    text: 'Why does batching signal events help server ingest performance?',
    options: [
      'It disables TLS',
      'It reduces HTTP round-trips per session',
      'It skips validation',
      'It bypasses authentication',
    ],
  },
];

const IDS = {
  admin: '00000000-0000-0000-0000-000000000001',
  proctor1: '00000000-0000-0000-0000-000000000002',
  proctor2: '00000000-0000-0000-0000-000000000003',
  cand1: '00000000-0000-0000-0000-000000000011',
  cand2: '00000000-0000-0000-0000-000000000012',
  cand3: '00000000-0000-0000-0000-000000000013',
  cand4: '00000000-0000-0000-0000-000000000014',
  cand5: '00000000-0000-0000-0000-000000000015',
  examActive: '11111111-1111-1111-1111-111111111111',
  examDraft: '11111111-1111-1111-1111-111111111112',
  examEnded: '11111111-1111-1111-1111-111111111113',
  session2: '22222222-2222-2222-2222-222222222202',
  session3: '22222222-2222-2222-2222-222222222203',
  flag1: '33333333-3333-3333-3333-333333333301',
  flag2: '33333333-3333-3333-3333-333333333302',
  flag3: '33333333-3333-3333-3333-333333333303',
};

function severityFromScore(score: number): Severity {
  if (score <= 0) return 'NONE';
  if (score <= 24) return 'LOW';
  if (score <= 49) return 'MEDIUM';
  return 'HIGH';
}

class MockDatabase {
  currentUserId: string | null = null;
  users: MockUserRecord[] = [];
  exams: ExamDto[] = [];
  assignments: AssignmentDto[] = [];
  sessions: MockSessionRecord[] = [];
  signals: SignalDto[] = [];
  flags: FlagDto[] = [];
  reviews: ReviewDto[] = [];
  auditLogs: AuditLogItemDto[] = [];
  loadTestReports: LoadTestReportDto[] = [];

  constructor() {
    this.reset();
  }

  reset(): void {
    const now = Date.now();
    const iso = (offsetMs: number) => new Date(now + offsetMs).toISOString();

    this.currentUserId = null;

    this.users = [
      { id: IDS.admin, username: 'admin', password: 'admin123', displayName: 'System Admin', role: 'ADMIN' },
      { id: IDS.proctor1, username: 'proctor1', password: 'proctor123', displayName: 'Proctor One', role: 'PROCTOR' },
      { id: IDS.proctor2, username: 'proctor2', password: 'proctor123', displayName: 'Proctor Two', role: 'PROCTOR' },
      { id: IDS.cand1, username: 'candidate1', password: 'cand123', displayName: 'Candidate 1', role: 'CANDIDATE' },
      { id: IDS.cand2, username: 'candidate2', password: 'cand123', displayName: 'Candidate 2', role: 'CANDIDATE' },
      { id: IDS.cand3, username: 'candidate3', password: 'cand123', displayName: 'Candidate 3', role: 'CANDIDATE' },
      { id: IDS.cand4, username: 'candidate4', password: 'cand123', displayName: 'Candidate 4', role: 'CANDIDATE' },
      { id: IDS.cand5, username: 'candidate5', password: 'cand123', displayName: 'Candidate 5', role: 'CANDIDATE' },
    ];

    this.exams = [
      {
        id: IDS.examActive,
        title: 'Demo Page-Integrity Exam',
        description: 'Controlled 5-question demo exam for first-party page integrity monitoring.',
        status: 'ACTIVE',
        startsAt: iso(-3600_000),
        endsAt: iso(3600_000 * 4),
        durationMinutes: 60,
        noticeVersion: 1,
        noticeText:
          'During this demo exam, only first-party page-integrity signals (tab visibility changes, window focus changes, fullscreen exits, and unexpected DOM elements inside the exam container) are recorded as advisory cues for human review. No keystrokes, clipboard data, screenshots, or other-tab information are collected.',
        createdAt: iso(-7200_000),
      },
      {
        id: IDS.examDraft,
        title: 'CS301 Operating Systems Midterm',
        description: 'Draft assessment pending proctor and candidate assignment verification.',
        status: 'DRAFT',
        startsAt: iso(86400_000),
        endsAt: iso(90000_000),
        durationMinutes: 90,
        noticeVersion: 1,
        noticeText:
          'First-party page integrity signals are collected during this exam solely as advisory review cues for proctors. Keystrokes, clipboard contents, screenshots, and external browser tabs are never accessed.',
        createdAt: iso(-3600_000 * 5),
      },
      {
        id: IDS.examEnded,
        title: 'SE204 Web Security Quiz',
        description: 'Completed cohort assessment with archived review cues.',
        status: 'ENDED',
        startsAt: iso(-86400_000 * 2),
        endsAt: iso(-82800_000 * 2),
        durationMinutes: 45,
        noticeVersion: 1,
        noticeText:
          'This exam collects first-party page visibility and exam-container DOM mutation signals as advisory cues for human review only.',
        createdAt: iso(-86400_000 * 3),
      },
    ];

    const mkAssign = (id: string, examId: string, userId: string, role: AssignmentRole): AssignmentDto => {
      const u = this.users.find((x) => x.id === userId)!;
      return {
        id,
        examId,
        user: { id: u.id, username: u.username, displayName: u.displayName },
        assignmentRole: role,
        createdAt: iso(-5000_000),
      };
    };

    this.assignments = [
      mkAssign('a1', IDS.examActive, IDS.proctor1, 'PROCTOR'),
      mkAssign('a2', IDS.examActive, IDS.cand1, 'CANDIDATE'),
      mkAssign('a3', IDS.examActive, IDS.cand2, 'CANDIDATE'),
      mkAssign('a4', IDS.examActive, IDS.cand3, 'CANDIDATE'),
      mkAssign('a5', IDS.examEnded, IDS.proctor1, 'PROCTOR'),
      mkAssign('a6', IDS.examEnded, IDS.cand1, 'CANDIDATE'),
    ];

    this.sessions = [
      {
        id: IDS.session2,
        examId: IDS.examActive,
        candidateId: IDS.cand2,
        status: 'ACTIVE',
        noticeAckedAt: iso(-1200_000),
        startedAt: iso(-1190_000),
        endedAt: null,
        lastSignalAt: iso(-30_000),
        riskScore: 95,
        signalCount: 4,
        flagCount: 2,
        nextExpectedSeq: 5,
        processedBatchIds: new Set(),
      },
      {
        id: IDS.session3,
        examId: IDS.examActive,
        candidateId: IDS.cand3,
        status: 'ACTIVE',
        noticeAckedAt: iso(-900_000),
        startedAt: iso(-890_000),
        endedAt: null,
        lastSignalAt: iso(-45_000),
        riskScore: 20,
        signalCount: 2,
        flagCount: 1,
        nextExpectedSeq: 3,
        processedBatchIds: new Set(),
      },
    ];

    this.signals = [
      {
        id: '44444444-4444-4444-4444-444444444401',
        sessionId: IDS.session2,
        type: 'DOM_ELEMENT_ADDED',
        clientTime: iso(-185_000),
        serverTime: iso(-184_000),
        payload: {
          tag: 'div',
          selector: 'div#exam-root > div.toast-ui',
          position: 'fixed',
          zIndex: 100,
          opacity: 1,
          pointerEvents: 'auto',
          coveragePct: 3.2,
          rect: { x: 980, y: 20, w: 260, h: 52 },
          textLen: 28,
          attrs: { 'data-exam-ui': 'toast' },
          allowlisted: true,
        },
        score: 0,
        ruleId: 'BENIGN',
        flagId: null,
      },
      {
        id: '44444444-4444-4444-4444-444444444402',
        sessionId: IDS.session2,
        type: 'DOM_ELEMENT_ADDED',
        clientTime: iso(-160_000),
        serverTime: iso(-159_000),
        payload: {
          tag: 'div',
          selector: 'div#exam-root > div#helper-overlay',
          id: 'helper-overlay',
          classes: ['overlay-layer'],
          position: 'fixed',
          zIndex: 2147483647,
          opacity: 0.05,
          pointerEvents: 'none',
          coveragePct: 92.4,
          rect: { x: 0, y: 0, w: 1280, h: 720 },
          textLen: 0,
          attrs: {},
          allowlisted: false,
        },
        score: 75,
        ruleId: 'R1_OVERLAY',
        flagId: IDS.flag1,
      },
      {
        id: '44444444-4444-4444-4444-444444444403',
        sessionId: IDS.session2,
        type: 'VISIBILITY_VISIBLE',
        clientTime: iso(-140_000),
        serverTime: iso(-139_000),
        payload: { visibilityState: 'visible', hiddenForMs: 8400 },
        score: 20,
        ruleId: 'R4_VIS_LONG',
        flagId: IDS.flag2,
      },
      {
        id: '44444444-4444-4444-4444-444444444404',
        sessionId: IDS.session2,
        type: 'WINDOW_FOCUS',
        clientTime: iso(-31_000),
        serverTime: iso(-30_000),
        payload: { blurredForMs: 2400 },
        score: 0,
        ruleId: 'BENIGN',
        flagId: null,
      },
      {
        id: '44444444-4444-4444-4444-444444444405',
        sessionId: IDS.session3,
        type: 'VISIBILITY_VISIBLE',
        clientTime: iso(-46_000),
        serverTime: iso(-45_000),
        payload: { visibilityState: 'visible', hiddenForMs: 6200 },
        score: 20,
        ruleId: 'R4_VIS_LONG',
        flagId: IDS.flag3,
      },
    ];

    const cand2Ref = this.userRef(IDS.cand2)!;
    const cand3Ref = this.userRef(IDS.cand3)!;

    this.flags = [
      {
        id: IDS.flag1,
        sessionId: IDS.session2,
        examId: IDS.examActive,
        candidate: cand2Ref,
        ruleId: 'R1_OVERLAY',
        severity: 'HIGH',
        score: 75,
        status: 'OPEN',
        title: 'Fixed translucent overlay observed above exam content',
        summary:
          'A fixed-position non-allowlisted element (z-index 2147483647, 92.4% viewport coverage, pointer-events: none) appeared inside the exam container.',
        advisory: true,
        firstSignalAt: iso(-159_000),
        lastSignalAt: iso(-159_000),
        signalCount: 1,
        createdAt: iso(-159_000),
        updatedAt: iso(-159_000),
      },
      {
        id: IDS.flag2,
        sessionId: IDS.session2,
        examId: IDS.examActive,
        candidate: cand2Ref,
        ruleId: 'R4_VIS_LONG',
        severity: 'LOW',
        score: 20,
        status: 'IN_REVIEW',
        title: 'Extended page visibility loss observed',
        summary: 'The exam tab remained hidden for 8.4 seconds before returning to visible.',
        advisory: true,
        firstSignalAt: iso(-139_000),
        lastSignalAt: iso(-139_000),
        signalCount: 1,
        createdAt: iso(-139_000),
        updatedAt: iso(-100_000),
      },
      {
        id: IDS.flag3,
        sessionId: IDS.session3,
        examId: IDS.examActive,
        candidate: cand3Ref,
        ruleId: 'R4_VIS_LONG',
        severity: 'LOW',
        score: 20,
        status: 'OPEN',
        title: 'Extended page visibility loss observed',
        summary: 'The exam tab remained hidden for 6.2 seconds before returning to visible.',
        advisory: true,
        firstSignalAt: iso(-45_000),
        lastSignalAt: iso(-45_000),
        signalCount: 1,
        createdAt: iso(-45_000),
        updatedAt: iso(-45_000),
      },
    ];

    this.reviews = [
      {
        id: '55555555-5555-5555-5555-555555555501',
        flagId: IDS.flag2,
        reviewer: this.userRef(IDS.proctor1)!,
        statusSet: 'IN_REVIEW',
        note: 'Monitoring for repeated visibility changes.',
        createdAt: iso(-100_000),
      },
    ];

    this.auditLogs = [
      {
        at: iso(-7200_000),
        actor: 'admin',
        action: 'EXAM_CREATED',
        targetType: 'Exam',
        targetId: IDS.examActive,
        detail: 'Created "Demo Page-Integrity Exam" (DRAFT)',
      },
      {
        at: iso(-5000_000),
        actor: 'admin',
        action: 'ASSIGNMENTS_UPDATED',
        targetType: 'Exam',
        targetId: IDS.examActive,
        detail: 'Assigned proctor1 and candidates 1..3',
      },
      {
        at: iso(-3600_000),
        actor: 'admin',
        action: 'EXAM_STATUS_CHANGED',
        targetType: 'Exam',
        targetId: IDS.examActive,
        detail: 'Transitioned exam status DRAFT -> ACTIVE',
      },
      {
        at: iso(-100_000),
        actor: 'proctor1',
        action: 'FLAG_REVIEWED',
        targetType: 'Flag',
        targetId: IDS.flag2,
        detail: 'Set status IN_REVIEW on R4_VIS_LONG flag',
      },
    ];

    this.loadTestReports = [
      {
        id: '20261203-141500',
        startedAt: iso(-3600_000 * 6),
        config: {
          sessions: 500,
          batchIntervalMs: 2000,
          durationSec: 120,
          signalsPerBatchAvg: 8,
        },
        summary: {
          requests: 30000,
          errors: 42,
          errorRatePct: 0.14,
          ingestLatencyMs: { p50: 18, p95: 112, p99: 215, max: 388 },
          signalsIngested: 240000,
          flagsRaised: 1840,
          wsLagMs: { p50: 45, p95: 290, p99: 610 },
          throughputReqPerSec: 250.0,
          app: { jvm: 'Java 21.0.5', db: 'postgres' },
        },
        verdict: 'PASS',
        thresholds: { p95Ms: 300, errorRatePct: 1, wsLagP95Ms: 2000 },
        markdownSummary:
          '# Load Test Report 20261203-141500\n- Verdict: **PASS**\n- 500 concurrent sessions, 30,000 batch requests, p95 ingest 112 ms (threshold 300 ms), WS p95 lag 290 ms.',
      },
      {
        id: '20261203-110200',
        startedAt: iso(-3600_000 * 10),
        config: {
          sessions: 500,
          batchIntervalMs: 2000,
          durationSec: 120,
          signalsPerBatchAvg: 8,
        },
        summary: {
          requests: 29850,
          errors: 412,
          errorRatePct: 1.38,
          ingestLatencyMs: { p50: 54, p95: 342, p99: 680, max: 1420 },
          signalsIngested: 235500,
          flagsRaised: 1790,
          wsLagMs: { p50: 95, p95: 780, p99: 1520 },
          throughputReqPerSec: 248.7,
          app: { jvm: 'Java 21.0.5', db: 'h2' },
        },
        verdict: 'FAIL',
        thresholds: { p95Ms: 300, errorRatePct: 1, wsLagP95Ms: 2000 },
        markdownSummary:
          '# Load Test Report 20261203-110200\n- Verdict: **FAIL**\n- H2 single-writer contention pushed p95 ingest to 342 ms and error rate to 1.38%.',
      },
    ];
  }

  getCurrentUser(): MockUserRecord | null {
    if (!this.currentUserId) return null;
    return this.users.find((u) => u.id === this.currentUserId) ?? null;
  }

  userRef(userId: string) {
    const u = this.users.find((x) => x.id === userId);
    if (!u) return null;
    return { id: u.id, username: u.username, displayName: u.displayName };
  }

  toSessionSummary(session: MockSessionRecord, redactScores: boolean): SessionSummaryDto {
    const candidate = this.userRef(session.candidateId) ?? {
      id: session.candidateId,
      username: 'unknown',
      displayName: 'Unknown',
    };
    const sessionFlags = this.flags.filter((f) => f.sessionId === session.id);
    const maxSev = sessionFlags.reduce<Severity>((acc, f) => {
      const order: Record<Severity, number> = { NONE: 0, LOW: 1, MEDIUM: 2, HIGH: 3 };
      return order[f.severity] > order[acc] ? f.severity : acc;
    }, 'NONE');

    return {
      id: session.id,
      examId: session.examId,
      candidate,
      status: session.status,
      startedAt: session.startedAt,
      endedAt: session.endedAt,
      lastSignalAt: session.lastSignalAt,
      riskScore: redactScores ? null : session.riskScore,
      signalCount: session.signalCount,
      flagCount: redactScores ? null : session.flagCount,
      maxSeverity: redactScores ? null : maxSev,
    };
  }

  isAssigned(examId: string, userId: string, role?: AssignmentRole): boolean {
    return this.assignments.some(
      (a) => a.examId === examId && a.user.id === userId && (!role || a.assignmentRole === role),
    );
  }

  ingestSignals(session: MockSessionRecord, batchId: string, inputs: SignalEventInput[]) {
    if (session.processedBatchIds.has(batchId)) {
      return { accepted: 0, duplicate: true, nextExpectedSeq: session.nextExpectedSeq };
    }
    session.processedBatchIds.add(batchId);
    const candidate = this.userRef(session.candidateId)!;

    let accepted = 0;
    for (const item of inputs) {
      accepted += 1;
      const serverTime = new Date().toISOString();
      const scored = this.scoreSignal(session.id, item);

      let linkedFlagId: string | null = null;
      if (scored.score > 0 && scored.ruleId) {
        const flag = this.upsertFlag(session, candidate, scored.ruleId, scored.score, scored.title, scored.summary, serverTime);
        linkedFlagId = flag.id;
      }

      const signalDto: SignalDto = {
        id: crypto.randomUUID(),
        sessionId: session.id,
        type: item.type,
        clientTime: item.clientTime,
        serverTime,
        payload: item.payload,
        score: scored.score,
        ruleId: scored.ruleId,
        flagId: linkedFlagId,
      };
      this.signals.push(signalDto);
      session.signalCount += 1;
      session.lastSignalAt = serverTime;
      if (item.seq >= session.nextExpectedSeq) {
        session.nextExpectedSeq = item.seq + 1;
      }
    }

    const sessionFlags = this.flags.filter((f) => f.sessionId === session.id);
    session.flagCount = sessionFlags.length;
    session.riskScore = Math.min(
      100,
      sessionFlags.reduce((sum, f) => sum + f.score, 0),
    );

    fakeStompBus.emitSessionEvent(session.examId, this.toSessionSummary(session, false));

    return { accepted, duplicate: false, nextExpectedSeq: session.nextExpectedSeq };
  }

  private scoreSignal(
    sessionId: string,
    input: SignalEventInput,
  ): { score: number; ruleId: string | null; title: string; summary: string } {
    const p = input.payload ?? {};
    const attrs = (p.attrs as Record<string, unknown> | undefined) ?? {};
    const serverAllowlisted = typeof attrs['data-exam-ui'] === 'string' && attrs['data-exam-ui'].length > 0;

    if (input.type === 'DOM_ELEMENT_ADDED') {
      const coveragePct = Number(p.coveragePct ?? 0);
      if (serverAllowlisted || coveragePct < 5) {
        return { score: 0, ruleId: 'BENIGN', title: '', summary: '' };
      }
      const position = String(p.position ?? '');
      const zIndex = Number(p.zIndex ?? 0);
      if (['fixed', 'absolute', 'sticky'].includes(position) && zIndex >= 1000 && coveragePct >= 30) {
        const pointerEvents = String(p.pointerEvents ?? 'auto');
        const opacity = Number(p.opacity ?? 1);
        const bonus = pointerEvents === 'none' || opacity < 0.2 ? 15 : 0;
        const score = 60 + bonus;
        return {
          score,
          ruleId: bonus > 0 ? 'R1_OVERLAY' : 'R1_OVERLAY',
          title: bonus > 0 ? 'Translucent fixed overlay observed above exam content' : 'Fixed overlay observed above exam content',
          summary: `Non-allowlisted ${position} element (z-index ${zIndex}, ${coveragePct.toFixed(1)}% coverage) appeared inside the exam container.`,
        };
      }
      return { score: 0, ruleId: 'BENIGN', title: '', summary: '' };
    }

    if (input.type === 'IFRAME_ADDED') {
      const crossOrigin = Boolean(p.crossOrigin);
      const coveragePct = Number(p.coveragePct ?? 0);
      if (crossOrigin || coveragePct >= 30) {
        return {
          score: 50,
          ruleId: 'R2_IFRAME',
          title: 'Unexpected iframe element observed in exam container',
          summary: `An iframe (${coveragePct.toFixed(1)}% coverage, crossOrigin=${crossOrigin}) was inserted inside the exam container.`,
        };
      }
      return { score: 0, ruleId: 'BENIGN', title: '', summary: '' };
    }

    if (input.type === 'DOM_ATTR_CHANGED' && p.protectedTarget === true) {
      return {
        score: 40,
        ruleId: 'R3_TAMPER',
        title: 'Protected exam container attribute modified',
        summary: `Attribute "${String(p.attribute ?? 'style')}" changed on a protected exam element.`,
      };
    }

    if (input.type === 'VISIBILITY_VISIBLE' && Number(p.hiddenForMs ?? 0) > 5000) {
      const recentHidden = this.signals.filter(
        (s) =>
          s.sessionId === sessionId &&
          s.type === 'VISIBILITY_HIDDEN' &&
          Date.now() - Date.parse(s.serverTime) <= 300_000,
      ).length;
      const bonus = recentHidden >= 3 ? 20 : 0;
      const sec = (Number(p.hiddenForMs) / 1000).toFixed(1);
      return {
        score: 20 + bonus,
        ruleId: 'R4_VIS_LONG',
        title: 'Extended page visibility loss observed',
        summary: `The exam tab was hidden for ${sec}s before returning to visible.`,
      };
    }

    if (input.type === 'WINDOW_FOCUS' && Number(p.blurredForMs ?? 0) > 10000) {
      const sec = (Number(p.blurredForMs) / 1000).toFixed(1);
      return {
        score: 10,
        ruleId: 'R5_BLUR_LONG',
        title: 'Extended window focus loss observed',
        summary: `The exam window lost focus for ${sec}s.`,
      };
    }

    if (input.type === 'FULLSCREEN_EXIT') {
      return {
        score: 15,
        ruleId: 'R6_FULLSCREEN',
        title: 'Fullscreen mode exited during exam',
        summary: 'Browser exited fullscreen mode while the exam session was active.',
      };
    }

    return { score: 0, ruleId: 'BENIGN', title: '', summary: '' };
  }

  private upsertFlag(
    session: MockSessionRecord,
    candidate: { id: string; username: string; displayName: string },
    ruleId: string,
    score: number,
    title: string,
    summary: string,
    nowIso: string,
  ): FlagDto {
    const existing = this.flags.find(
      (f) =>
        f.sessionId === session.id &&
        f.ruleId === ruleId &&
        Date.now() - Date.parse(f.lastSignalAt) <= 30_000,
    );

    if (existing) {
      existing.lastSignalAt = nowIso;
      existing.updatedAt = nowIso;
      existing.signalCount += 1;
      existing.score = Math.max(existing.score, score);
      existing.severity = severityFromScore(existing.score);
      fakeStompBus.emitFlagEvent('FLAG_UPDATED', session.examId, existing);
      return existing;
    }

    const created: FlagDto = {
      id: crypto.randomUUID(),
      sessionId: session.id,
      examId: session.examId,
      candidate,
      ruleId,
      severity: severityFromScore(score),
      score,
      status: 'OPEN',
      title,
      summary,
      advisory: true,
      firstSignalAt: nowIso,
      lastSignalAt: nowIso,
      signalCount: 1,
      createdAt: nowIso,
      updatedAt: nowIso,
    };
    this.flags.unshift(created);
    fakeStompBus.emitFlagEvent('FLAG_CREATED', session.examId, created);
    return created;
  }

  getTimeline(sessionId: string, includeBenign: boolean): TimelineItemDto[] {
    const session = this.sessions.find((s) => s.id === sessionId);
    if (!session) return [];
    const items: TimelineItemDto[] = [];

    if (session.noticeAckedAt) {
      items.push({
        at: session.noticeAckedAt,
        kind: 'NOTICE_ACKED',
        ref: session.id,
        label: 'Monitoring notice acknowledged',
        severity: null,
        payload: {},
      });
    }
    if (session.startedAt) {
      items.push({
        at: session.startedAt,
        kind: 'SESSION_STARTED',
        ref: session.id,
        label: 'Exam session started',
        severity: null,
        payload: {},
      });
    }

    for (const sig of this.signals.filter((s) => s.sessionId === sessionId)) {
      if (!includeBenign && sig.score <= 0) continue;
      items.push({
        at: sig.serverTime,
        kind: 'SIGNAL',
        ref: sig.id,
        label: `${sig.type}${sig.ruleId ? ` (${sig.ruleId})` : ''}`,
        severity: severityFromScore(sig.score),
        payload: { ...sig.payload, score: sig.score, ruleId: sig.ruleId, flagId: sig.flagId },
      });
    }

    const sessionFlags = this.flags.filter((f) => f.sessionId === sessionId);
    for (const flag of sessionFlags) {
      items.push({
        at: flag.createdAt,
        kind: 'FLAG_CREATED',
        ref: flag.id,
        label: flag.title,
        severity: flag.severity,
        payload: { flagId: flag.id, ruleId: flag.ruleId, score: flag.score },
      });
      for (const rev of this.reviews.filter((r) => r.flagId === flag.id)) {
        items.push({
          at: rev.createdAt,
          kind: 'REVIEW',
          ref: rev.id,
          label: `Reviewed -> ${rev.statusSet} by ${rev.reviewer.displayName}`,
          severity: flag.severity,
          payload: { flagId: flag.id, note: rev.note, statusSet: rev.statusSet },
        });
      }
    }

    if (session.endedAt) {
      items.push({
        at: session.endedAt,
        kind: 'SESSION_ENDED',
        ref: session.id,
        label: 'Exam session ended',
        severity: null,
        payload: {},
      });
    }

    return items.sort((a, b) => Date.parse(a.at) - Date.parse(b.at));
  }

  addAudit(actor: string, action: string, targetType: string, targetId: string, detail: string) {
    this.auditLogs.unshift({
      at: new Date().toISOString(),
      actor,
      action,
      targetType,
      targetId,
      detail,
    });
  }

  computeNextReviewStatusAllowed(current: FlagStatus, next: 'IN_REVIEW' | 'CONFIRMED' | 'DISMISSED', note?: string): boolean {
    if (current === 'OPEN') return ['IN_REVIEW', 'CONFIRMED', 'DISMISSED'].includes(next);
    if (current === 'IN_REVIEW') return ['CONFIRMED', 'DISMISSED'].includes(next);
    if (current === 'CONFIRMED' && next === 'DISMISSED') return Boolean(note && note.trim().length > 0);
    if (current === 'DISMISSED' && next === 'CONFIRMED') return Boolean(note && note.trim().length > 0);
    return false;
  }

  updateExamStatus(exam: ExamDto, nextStatus: ExamStatus): boolean {
    if (exam.status === 'DRAFT' && nextStatus === 'ACTIVE') {
      const proctors = this.assignments.filter((a) => a.examId === exam.id && a.assignmentRole === 'PROCTOR').length;
      const cands = this.assignments.filter((a) => a.examId === exam.id && a.assignmentRole === 'CANDIDATE').length;
      if (proctors < 1 || cands < 1) return false;
      exam.status = 'ACTIVE';
      return true;
    }
    if (exam.status === 'ACTIVE' && nextStatus === 'ENDED') {
      exam.status = 'ENDED';
      const now = new Date().toISOString();
      for (const s of this.sessions) {
        if (s.examId === exam.id && (s.status === 'CREATED' || s.status === 'ACTIVE')) {
          s.status = s.status === 'CREATED' ? 'ABANDONED' : 'ENDED';
          s.endedAt = now;
          fakeStompBus.emitSessionEvent(exam.id, this.toSessionSummary(s, false));
        }
      }
      return true;
    }
    return false;
  }

  createUser(username: string, password: string, displayName: string, role: Role): MockUserRecord | null {
    if (this.users.some((u) => u.username === username)) return null;
    const created: MockUserRecord = {
      id: crypto.randomUUID(),
      username,
      password,
      displayName,
      role,
    };
    this.users.push(created);
    return created;
  }
}

export const mockDb = new MockDatabase();
