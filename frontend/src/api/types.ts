export type Role = 'ADMIN' | 'PROCTOR' | 'CANDIDATE';
export type ExamStatus = 'DRAFT' | 'ACTIVE' | 'ENDED';
export type SessionStatus = 'CREATED' | 'ACTIVE' | 'ENDED' | 'ABANDONED';
export type SignalType =
  | 'VISIBILITY_HIDDEN'
  | 'VISIBILITY_VISIBLE'
  | 'WINDOW_BLUR'
  | 'WINDOW_FOCUS'
  | 'DOM_ELEMENT_ADDED'
  | 'DOM_ELEMENT_REMOVED'
  | 'DOM_ATTR_CHANGED'
  | 'IFRAME_ADDED'
  | 'FULLSCREEN_EXIT';

export type Severity = 'NONE' | 'LOW' | 'MEDIUM' | 'HIGH';
export type FlagStatus = 'OPEN' | 'IN_REVIEW' | 'CONFIRMED' | 'DISMISSED';
export type AssignmentRole = 'PROCTOR' | 'CANDIDATE';

export type ErrorCode =
  | 'VALIDATION_FAILED'
  | 'UNAUTHENTICATED'
  | 'FORBIDDEN'
  | 'NOT_FOUND'
  | 'CONFLICT'
  | 'EXAM_NOT_ACTIVE'
  | 'NOT_ASSIGNED'
  | 'NOTICE_NOT_ACKNOWLEDGED'
  | 'SESSION_CLOSED'
  | 'PAYLOAD_TOO_LARGE'
  | 'RATE_LIMITED';

export interface FieldIssue {
  field: string;
  issue: string;
}

export interface ApiError {
  status: number;
  code: ErrorCode | string;
  message: string;
  details: FieldIssue[];
  timestamp: string;
}

export interface AuthUserDto {
  id: string;
  username: string;
  displayName: string;
  role: Role;
}

export interface UserRefDto {
  id: string;
  username: string;
  displayName: string;
}

export interface PagedResponse<T> {
  items: T[];
  page: number;
  size: number;
  total: number;
}

export interface ExamDto {
  id: string;
  title: string;
  description: string | null;
  status: ExamStatus;
  startsAt: string | null;
  endsAt: string | null;
  durationMinutes: number;
  noticeVersion: number;
  noticeText: string;
  createdAt: string;
}

export interface AssignmentDto {
  id: string;
  examId: string;
  user: UserRefDto;
  assignmentRole: AssignmentRole;
  createdAt: string;
}

export interface SessionSummaryDto {
  id: string;
  examId: string;
  candidate: UserRefDto;
  status: SessionStatus;
  startedAt: string | null;
  endedAt: string | null;
  lastSignalAt: string | null;
  riskScore: number | null;
  signalCount: number;
  flagCount: number | null;
  maxSeverity: Severity | null;
}

export interface SignalDto {
  id: string;
  sessionId: string;
  type: SignalType;
  clientTime: string;
  serverTime: string;
  payload: Record<string, unknown>;
  score: number;
  ruleId: string | null;
  flagId: string | null;
}

export interface FlagDto {
  id: string;
  sessionId: string;
  examId: string;
  candidate: UserRefDto;
  ruleId: string;
  severity: Severity;
  score: number;
  status: FlagStatus;
  title: string;
  summary: string;
  advisory: true;
  firstSignalAt: string;
  lastSignalAt: string;
  signalCount: number;
  createdAt: string;
  updatedAt: string;
}

export interface ReviewDto {
  id: string;
  flagId: string;
  reviewer: UserRefDto;
  statusSet: FlagStatus;
  note: string | null;
  createdAt: string;
}

export type TimelineItemKind =
  | 'SIGNAL'
  | 'FLAG_CREATED'
  | 'FLAG_UPDATED'
  | 'REVIEW'
  | 'SESSION_STARTED'
  | 'SESSION_ENDED'
  | 'NOTICE_ACKED';

export interface TimelineItemDto {
  at: string;
  kind: TimelineItemKind;
  ref: string;
  label: string;
  severity: Severity | null;
  payload: Record<string, unknown>;
}

export type WsEventType =
  | 'FLAG_CREATED'
  | 'FLAG_UPDATED'
  | 'FLAG_REVIEWED'
  | 'SESSION_UPDATED';

export interface WsEventEnvelope {
  type: WsEventType;
  examId: string;
  at: string;
  flag?: FlagDto | null;
  session?: SessionSummaryDto | null;
}

// Candidate API shapes
export interface StartSessionResponse {
  sessionId: string;
  status: SessionStatus;
  noticeVersion: number;
  noticeText: string;
  requiresAck: boolean;
}

export interface ExamQuestionDto {
  id: string;
  text: string;
  options: string[];
}

export interface ExamPaperResponse {
  examTitle: string;
  durationMinutes: number;
  endsAt: string | null;
  questions: ExamQuestionDto[];
}

export interface SignalEventInput {
  type: SignalType;
  clientTime: string;
  seq: number;
  payload: Record<string, unknown>;
}

export interface SignalBatchRequest {
  batchId: string;
  clientSentAt: string;
  signals: SignalEventInput[];
}

export interface SignalBatchResponse {
  accepted: number;
  duplicate: boolean;
  nextExpectedSeq: number;
}

// Proctor API shapes
export interface ProctorExamOverviewDto {
  exam: ExamDto;
  sessionCount: number;
  activeSessionCount: number;
  openFlagCount: number;
  highOpenFlagCount: number;
}

export interface FlagDetailResponse {
  flag: FlagDto;
  evidence: SignalDto[];
  context: SignalDto[];
  reviews: ReviewDto[];
}

export interface FlagReviewRequest {
  status: 'IN_REVIEW' | 'CONFIRMED' | 'DISMISSED';
  note?: string;
}

export interface FlagReviewResponse {
  flag: FlagDto;
  review: ReviewDto;
}

export interface WsInfoResponse {
  endpoint: string;
  sockjsEndpoint: string;
  topics: string[];
}

// Admin API shapes
export interface CreateOrUpdateExamRequest {
  title: string;
  description?: string;
  startsAt?: string | null;
  endsAt?: string | null;
  durationMinutes: number;
  noticeText: string;
}

export interface CreateUserRequest {
  username: string;
  password: string;
  displayName: string;
  role: Role;
}

export interface BulkAssignmentResponse {
  created: number;
  skipped: number;
}

export interface AdminExamOverviewDto {
  exam: ExamDto;
  proctorCount: number;
  candidateCount: number;
  sessionCount: number;
  activeSessionCount: number;
  flagCounts: Record<FlagStatus, number>;
  severityCounts: {
    LOW: number;
    MEDIUM: number;
    HIGH: number;
  };
}

export interface AuditLogItemDto {
  at: string;
  actor: string;
  action: string;
  targetType: string;
  targetId: string;
  detail: string;
}

export interface LoadTestSeedRequest {
  sessions: number;
  proctors: number;
  examTitle?: string;
}

export interface LoadTestSeedResponse {
  examId: string;
  candidateUsernamePrefix: string;
  password: string;
  proctorUsernames: string[];
}

export interface LoadTestSummary {
  requests: number;
  errors: number;
  errorRatePct: number;
  ingestLatencyMs: {
    p50: number;
    p95: number;
    p99: number;
    max: number;
  };
  signalsIngested: number;
  flagsRaised: number;
  wsLagMs: {
    p50: number;
    p95: number;
    p99: number;
  };
  throughputReqPerSec: number;
  app: {
    jvm: string;
    db: string;
  };
}

export interface LoadTestReportDto {
  id: string;
  startedAt: string;
  config: {
    sessions: number;
    batchIntervalMs: number;
    durationSec: number;
    signalsPerBatchAvg: number;
  };
  summary: LoadTestSummary;
  verdict: 'PASS' | 'FAIL';
  thresholds: {
    p95Ms: number;
    errorRatePct: number;
    wsLagP95Ms: number;
  };
  markdownSummary?: string;
}
