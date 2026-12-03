import { http, HttpResponse } from 'msw';
import type {
  AssignmentRole,
  CreateOrUpdateExamRequest,
  CreateUserRequest,
  ExamStatus,
  FlagReviewRequest,
  FlagStatus,
  LoadTestSeedRequest,
  Role,
  Severity,
  SignalBatchRequest,
} from '../api/types';
import { DEMO_QUESTIONS, mockDb } from './db';
import { fakeStompBus } from './fakeStomp';

function apiError(
  status: number,
  code: string,
  message: string,
  details: Array<{ field: string; issue: string }> = [],
) {
  return HttpResponse.json(
    {
      status,
      code,
      message,
      details,
      timestamp: new Date().toISOString(),
    },
    { status },
  );
}

function requireAuth() {
  const user = mockDb.getCurrentUser();
  if (!user) {
    return { error: apiError(401, 'UNAUTHENTICATED', 'Authentication required'), user: null };
  }
  return { error: null, user };
}

function paginate<T>(items: T[], url: URL) {
  const page = Math.max(0, Number(url.searchParams.get('page') ?? 0) || 0);
  const size = Math.max(1, Number(url.searchParams.get('size') ?? 20) || 20);
  const start = page * size;
  return {
    items: items.slice(start, start + size),
    page,
    size,
    total: items.length,
  };
}

export const handlers = [
  // Health
  http.get('/actuator/health', () => {
    return HttpResponse.json({ status: 'UP' });
  }),

  // Auth
  http.post('/api/auth/login', async ({ request }) => {
    const body = (await request.json()) as { username?: string; password?: string };
    const found = mockDb.users.find(
      (u) => u.username === body.username && u.password === body.password,
    );
    if (!found) {
      return apiError(401, 'UNAUTHENTICATED', 'Invalid username or password');
    }
    mockDb.currentUserId = found.id;
    return HttpResponse.json({
      id: found.id,
      username: found.username,
      displayName: found.displayName,
      role: found.role,
    });
  }),

  http.post('/api/auth/logout', () => {
    mockDb.currentUserId = null;
    return new HttpResponse(null, { status: 204 });
  }),

  http.get('/api/auth/me', () => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    return HttpResponse.json({
      id: user.id,
      username: user.username,
      displayName: user.displayName,
      role: user.role,
    });
  }),

  // Shared Exams list & detail
  http.get('/api/exams', ({ request }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    const url = new URL(request.url);
    const statusFilter = url.searchParams.get('status') as ExamStatus | null;

    let exams = mockDb.exams;
    if (user.role !== 'ADMIN') {
      exams = exams.filter((e) => mockDb.isAssigned(e.id, user.id));
    }
    if (statusFilter) {
      exams = exams.filter((e) => e.status === statusFilter);
    }
    return HttpResponse.json(paginate(exams, url));
  }),

  http.get('/api/exams/:examId', ({ params }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    const exam = mockDb.exams.find((e) => e.id === params.examId);
    if (!exam) return apiError(404, 'NOT_FOUND', 'Exam not found');
    if (user.role !== 'ADMIN' && !mockDb.isAssigned(exam.id, user.id)) {
      return apiError(403, 'NOT_ASSIGNED', 'Not assigned to this exam');
    }
    return HttpResponse.json(exam);
  }),

  // Admin Exam CRUD
  http.post('/api/exams', async ({ request }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'ADMIN') return apiError(403, 'FORBIDDEN', 'Admin role required');

    const body = (await request.json()) as Partial<CreateOrUpdateExamRequest>;
    const issues: Array<{ field: string; issue: string }> = [];
    if (!body.title || body.title.trim().length < 1 || body.title.trim().length > 120) {
      issues.push({ field: 'title', issue: 'Title must be 1 to 120 characters' });
    }
    if (!body.durationMinutes || body.durationMinutes < 5 || body.durationMinutes > 480) {
      issues.push({ field: 'durationMinutes', issue: 'Duration must be between 5 and 480 minutes' });
    }
    if (!body.noticeText || body.noticeText.trim().length < 20) {
      issues.push({ field: 'noticeText', issue: 'Notice text must be at least 20 characters' });
    }
    if (issues.length > 0) {
      return apiError(400, 'VALIDATION_FAILED', 'Invalid exam details', issues);
    }

    const created = {
      id: crypto.randomUUID(),
      title: body.title!.trim(),
      description: body.description ?? null,
      status: 'DRAFT' as const,
      startsAt: body.startsAt ?? null,
      endsAt: body.endsAt ?? null,
      durationMinutes: body.durationMinutes!,
      noticeVersion: 1,
      noticeText: body.noticeText!.trim(),
      createdAt: new Date().toISOString(),
    };
    mockDb.exams.unshift(created);
    mockDb.addAudit(user.username, 'EXAM_CREATED', 'Exam', created.id, `Created "${created.title}"`);
    return HttpResponse.json(created, { status: 201 });
  }),

  http.put('/api/exams/:examId', async ({ params, request }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'ADMIN') return apiError(403, 'FORBIDDEN', 'Admin role required');

    const exam = mockDb.exams.find((e) => e.id === params.examId);
    if (!exam) return apiError(404, 'NOT_FOUND', 'Exam not found');
    if (exam.status === 'ENDED') {
      return apiError(409, 'CONFLICT', 'Ended exams cannot be modified');
    }

    const body = (await request.json()) as Partial<CreateOrUpdateExamRequest>;
    const issues: Array<{ field: string; issue: string }> = [];
    if (!body.title || body.title.trim().length < 1 || body.title.trim().length > 120) {
      issues.push({ field: 'title', issue: 'Title must be 1 to 120 characters' });
    }
    if (!body.durationMinutes || body.durationMinutes < 5 || body.durationMinutes > 480) {
      issues.push({ field: 'durationMinutes', issue: 'Duration must be between 5 and 480 minutes' });
    }
    if (!body.noticeText || body.noticeText.trim().length < 20) {
      issues.push({ field: 'noticeText', issue: 'Notice text must be at least 20 characters' });
    }
    if (issues.length > 0) {
      return apiError(400, 'VALIDATION_FAILED', 'Invalid exam details', issues);
    }

    if (body.noticeText!.trim() !== exam.noticeText) {
      exam.noticeVersion += 1;
    }
    exam.title = body.title!.trim();
    exam.description = body.description ?? null;
    exam.startsAt = body.startsAt ?? null;
    exam.endsAt = body.endsAt ?? null;
    exam.durationMinutes = body.durationMinutes!;
    exam.noticeText = body.noticeText!.trim();

    mockDb.addAudit(user.username, 'EXAM_UPDATED', 'Exam', exam.id, `Updated "${exam.title}"`);
    return HttpResponse.json(exam);
  }),

  http.put('/api/exams/:examId/status', async ({ params, request }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'ADMIN') return apiError(403, 'FORBIDDEN', 'Admin role required');

    const exam = mockDb.exams.find((e) => e.id === params.examId);
    if (!exam) return apiError(404, 'NOT_FOUND', 'Exam not found');

    const body = (await request.json()) as { status?: ExamStatus };
    if (!body.status || !['ACTIVE', 'ENDED'].includes(body.status)) {
      return apiError(400, 'VALIDATION_FAILED', 'Status must be ACTIVE or ENDED');
    }

    const prevStatus = exam.status;
    if (!mockDb.updateExamStatus(exam, body.status)) {
      const msg =
        prevStatus === 'DRAFT' && body.status === 'ACTIVE'
          ? 'At least 1 proctor and 1 candidate must be assigned before activating an exam.'
          : `Cannot transition exam from ${prevStatus} to ${body.status}`;
      return apiError(409, 'CONFLICT', msg);
    }

    mockDb.addAudit(
      user.username,
      'EXAM_STATUS_CHANGED',
      'Exam',
      exam.id,
      `Transitioned ${prevStatus} -> ${exam.status}`,
    );
    return HttpResponse.json(exam);
  }),

  http.delete('/api/exams/:examId', ({ params }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'ADMIN') return apiError(403, 'FORBIDDEN', 'Admin role required');

    const idx = mockDb.exams.findIndex((e) => e.id === params.examId);
    if (idx === -1) return apiError(404, 'NOT_FOUND', 'Exam not found');
    const exam = mockDb.exams[idx];
    const hasSessions = mockDb.sessions.some((s) => s.examId === exam.id);
    if (exam.status !== 'DRAFT' || hasSessions) {
      return apiError(409, 'CONFLICT', 'Only DRAFT exams without sessions can be deleted');
    }
    mockDb.exams.splice(idx, 1);
    return new HttpResponse(null, { status: 204 });
  }),

  // Admin Users
  http.get('/api/admin/users', ({ request }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'ADMIN') return apiError(403, 'FORBIDDEN', 'Admin role required');

    const url = new URL(request.url);
    const roleFilter = url.searchParams.get('role') as Role | null;
    const q = (url.searchParams.get('q') ?? '').trim().toLowerCase();

    let list = mockDb.users.map(({ password: _pw, ...rest }) => rest);
    if (roleFilter) list = list.filter((u) => u.role === roleFilter);
    if (q) {
      list = list.filter(
        (u) => u.username.toLowerCase().includes(q) || u.displayName.toLowerCase().includes(q),
      );
    }
    return HttpResponse.json(paginate(list, url));
  }),

  http.post('/api/admin/users', async ({ request }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'ADMIN') return apiError(403, 'FORBIDDEN', 'Admin role required');

    const body = (await request.json()) as Partial<CreateUserRequest>;
    const issues: Array<{ field: string; issue: string }> = [];
    if (!body.username || body.username.trim().length < 2) {
      issues.push({ field: 'username', issue: 'Username is required (min 2 chars)' });
    }
    if (!body.password || body.password.length < 8) {
      issues.push({ field: 'password', issue: 'Password must be at least 8 characters' });
    }
    if (!body.displayName || body.displayName.trim().length < 1) {
      issues.push({ field: 'displayName', issue: 'Display name is required' });
    }
    if (!body.role || !['ADMIN', 'PROCTOR', 'CANDIDATE'].includes(body.role)) {
      issues.push({ field: 'role', issue: 'Role must be ADMIN, PROCTOR, or CANDIDATE' });
    }
    if (issues.length > 0) {
      return apiError(400, 'VALIDATION_FAILED', 'Invalid user fields', issues);
    }

    const created = mockDb.createUser(
      body.username!.trim(),
      body.password!,
      body.displayName!.trim(),
      body.role!,
    );
    if (!created) {
      return apiError(409, 'CONFLICT', 'Username already exists');
    }
    mockDb.addAudit(user.username, 'USER_CREATED', 'User', created.id, `Created ${created.username} (${created.role})`);
    const { password: _pw, ...dto } = created;
    return HttpResponse.json(dto, { status: 201 });
  }),

  // Admin Assignments
  http.get('/api/exams/:examId/assignments', ({ params, request }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'ADMIN') return apiError(403, 'FORBIDDEN', 'Admin role required');

    const url = new URL(request.url);
    const roleFilter = url.searchParams.get('assignmentRole') as AssignmentRole | null;
    let items = mockDb.assignments.filter((a) => a.examId === params.examId);
    if (roleFilter) items = items.filter((a) => a.assignmentRole === roleFilter);
    return HttpResponse.json(items);
  }),

  http.post('/api/exams/:examId/assignments', async ({ params, request }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'ADMIN') return apiError(403, 'FORBIDDEN', 'Admin role required');

    const exam = mockDb.exams.find((e) => e.id === params.examId);
    if (!exam) return apiError(404, 'NOT_FOUND', 'Exam not found');
    if (exam.status === 'ENDED') return apiError(409, 'CONFLICT', 'Exam has ended');

    const body = (await request.json()) as { userId: string; assignmentRole: AssignmentRole };
    const target = mockDb.users.find((u) => u.id === body.userId);
    if (!target) return apiError(404, 'NOT_FOUND', 'User not found');
    if (target.role !== body.assignmentRole) {
      return apiError(400, 'VALIDATION_FAILED', 'Assignment role must match user role');
    }
    if (mockDb.assignments.some((a) => a.examId === exam.id && a.user.id === target.id)) {
      return apiError(409, 'CONFLICT', 'User is already assigned to this exam');
    }
    const created = {
      id: crypto.randomUUID(),
      examId: exam.id,
      user: { id: target.id, username: target.username, displayName: target.displayName },
      assignmentRole: body.assignmentRole,
      createdAt: new Date().toISOString(),
    };
    mockDb.assignments.push(created);
    mockDb.addAudit(user.username, 'ASSIGNMENT_ADDED', 'Exam', exam.id, `Assigned ${target.username} as ${body.assignmentRole}`);
    return HttpResponse.json(created, { status: 201 });
  }),

  http.post('/api/exams/:examId/assignments/bulk', async ({ params, request }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'ADMIN') return apiError(403, 'FORBIDDEN', 'Admin role required');

    const exam = mockDb.exams.find((e) => e.id === params.examId);
    if (!exam) return apiError(404, 'NOT_FOUND', 'Exam not found');
    if (exam.status === 'ENDED') return apiError(409, 'CONFLICT', 'Exam has ended');

    const body = (await request.json()) as { userIds: string[]; assignmentRole: AssignmentRole };
    let created = 0;
    let skipped = 0;

    for (const userId of body.userIds) {
      const target = mockDb.users.find((u) => u.id === userId);
      if (!target || target.role !== body.assignmentRole) {
        skipped += 1;
        continue;
      }
      if (mockDb.assignments.some((a) => a.examId === exam.id && a.user.id === target.id)) {
        skipped += 1;
        continue;
      }
      mockDb.assignments.push({
        id: crypto.randomUUID(),
        examId: exam.id,
        user: { id: target.id, username: target.username, displayName: target.displayName },
        assignmentRole: body.assignmentRole,
        createdAt: new Date().toISOString(),
      });
      created += 1;
    }

    mockDb.addAudit(
      user.username,
      'ASSIGNMENT_BULK_ADDED',
      'Exam',
      exam.id,
      `Bulk assigned ${created} (${skipped} skipped) as ${body.assignmentRole}`,
    );
    return HttpResponse.json({ created, skipped });
  }),

  http.delete('/api/exams/:examId/assignments/:assignmentId', ({ params }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'ADMIN') return apiError(403, 'FORBIDDEN', 'Admin role required');

    const idx = mockDb.assignments.findIndex(
      (a) => a.id === params.assignmentId && a.examId === params.examId,
    );
    if (idx === -1) return apiError(404, 'NOT_FOUND', 'Assignment not found');

    const assignment = mockDb.assignments[idx];
    const hasSession = mockDb.sessions.some(
      (s) => s.examId === assignment.examId && s.candidateId === assignment.user.id,
    );
    if (hasSession) {
      return apiError(409, 'CONFLICT', 'Cannot remove candidate who already has a session');
    }
    mockDb.assignments.splice(idx, 1);
    mockDb.addAudit(user.username, 'ASSIGNMENT_REMOVED', 'Exam', assignment.examId, `Removed ${assignment.user.username}`);
    return new HttpResponse(null, { status: 204 });
  }),

  // Admin Overview + Audit
  http.get('/api/admin/exams/:examId/overview', ({ params }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'ADMIN') return apiError(403, 'FORBIDDEN', 'Admin role required');

    const exam = mockDb.exams.find((e) => e.id === params.examId);
    if (!exam) return apiError(404, 'NOT_FOUND', 'Exam not found');

    const assigns = mockDb.assignments.filter((a) => a.examId === exam.id);
    const sessions = mockDb.sessions.filter((s) => s.examId === exam.id);
    const flags = mockDb.flags.filter((f) => f.examId === exam.id);

    const flagCounts = { OPEN: 0, IN_REVIEW: 0, CONFIRMED: 0, DISMISSED: 0 };
    const severityCounts = { LOW: 0, MEDIUM: 0, HIGH: 0 };

    for (const f of flags) {
      flagCounts[f.status] += 1;
      if (f.severity === 'LOW' || f.severity === 'MEDIUM' || f.severity === 'HIGH') {
        severityCounts[f.severity] += 1;
      }
    }

    return HttpResponse.json({
      exam,
      proctorCount: assigns.filter((a) => a.assignmentRole === 'PROCTOR').length,
      candidateCount: assigns.filter((a) => a.assignmentRole === 'CANDIDATE').length,
      sessionCount: sessions.length,
      activeSessionCount: sessions.filter((s) => s.status === 'ACTIVE').length,
      flagCounts,
      severityCounts,
    });
  }),

  http.get('/api/admin/audit', ({ request }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'ADMIN') return apiError(403, 'FORBIDDEN', 'Admin role required');

    const url = new URL(request.url);
    return HttpResponse.json(paginate(mockDb.auditLogs, url));
  }),

  // Admin Loadtest
  http.post('/api/admin/loadtest/seed', async ({ request }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'ADMIN') return apiError(403, 'FORBIDDEN', 'Admin role required');

    const body = (await request.json()) as LoadTestSeedRequest;
    const count = Math.max(1, Math.min(2000, body.sessions || 50));
    const proctorCount = Math.max(1, Math.min(10, body.proctors || 1));
    const title = body.examTitle?.trim() || `Load Test Exam (${count} sessions)`;

    let exam = mockDb.exams.find((e) => e.title === title);
    if (!exam) {
      exam = {
        id: crypto.randomUUID(),
        title,
        description: `Synthetic load-test exam seeded with ${count} sessions.`,
        status: 'ACTIVE',
        startsAt: new Date().toISOString(),
        endsAt: new Date(Date.now() + 3600_000).toISOString(),
        durationMinutes: 60,
        noticeVersion: 1,
        noticeText: 'Synthetic load test monitoring notice for automated performance evaluation.',
        createdAt: new Date().toISOString(),
      };
      mockDb.exams.unshift(exam);
    }

    const proctors = mockDb.users.filter((u) => u.role === 'PROCTOR').slice(0, proctorCount);
    for (const p of proctors) {
      if (!mockDb.isAssigned(exam.id, p.id, 'PROCTOR')) {
        mockDb.assignments.push({
          id: crypto.randomUUID(),
          examId: exam.id,
          user: { id: p.id, username: p.username, displayName: p.displayName },
          assignmentRole: 'PROCTOR',
          createdAt: new Date().toISOString(),
        });
      }
    }

    mockDb.addAudit(user.username, 'LOADTEST_SEEDED', 'Exam', exam.id, `Seeded ${count} sessions / ${proctors.length} proctors`);
    return HttpResponse.json(
      {
        examId: exam.id,
        candidateUsernamePrefix: 'load_c',
        password: 'load-pass-1',
        proctorUsernames: proctors.map((p) => p.username),
      },
      { status: 201 },
    );
  }),

  http.delete('/api/admin/loadtest/:examId', ({ params }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'ADMIN') return apiError(403, 'FORBIDDEN', 'Admin role required');

    mockDb.exams = mockDb.exams.filter((e) => e.id !== params.examId);
    mockDb.assignments = mockDb.assignments.filter((a) => a.examId !== params.examId);
    mockDb.sessions = mockDb.sessions.filter((s) => s.examId !== params.examId);
    mockDb.flags = mockDb.flags.filter((f) => f.examId !== params.examId);
    return new HttpResponse(null, { status: 204 });
  }),

  http.get('/api/admin/loadtest/results', () => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'ADMIN') return apiError(403, 'FORBIDDEN', 'Admin role required');

    return HttpResponse.json(mockDb.loadTestReports);
  }),

  http.get('/api/admin/loadtest/results/:id', ({ params }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'ADMIN') return apiError(403, 'FORBIDDEN', 'Admin role required');

    const report = mockDb.loadTestReports.find((r) => r.id === params.id);
    if (!report) return apiError(404, 'NOT_FOUND', 'Load test report not found');
    return HttpResponse.json(report);
  }),

  // Candidate endpoints
  http.post('/api/exams/:examId/sessions', ({ params }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'CANDIDATE') return apiError(403, 'FORBIDDEN', 'Candidate role required');

    const exam = mockDb.exams.find((e) => e.id === params.examId);
    if (!exam) return apiError(404, 'NOT_FOUND', 'Exam not found');
    if (!mockDb.isAssigned(exam.id, user.id, 'CANDIDATE')) {
      return apiError(403, 'NOT_ASSIGNED', 'You are not assigned to this exam');
    }
    if (exam.status !== 'ACTIVE') {
      return apiError(409, 'EXAM_NOT_ACTIVE', 'Exam is not currently active');
    }

    const existing = mockDb.sessions.find(
      (s) => s.examId === exam.id && s.candidateId === user.id && (s.status === 'CREATED' || s.status === 'ACTIVE'),
    );
    if (existing) {
      return HttpResponse.json(
        {
          sessionId: existing.id,
          status: existing.status,
          noticeVersion: exam.noticeVersion,
          noticeText: exam.noticeText,
          requiresAck: existing.noticeAckedAt === null,
        },
        { status: 200 },
      );
    }

    const created = {
      id: crypto.randomUUID(),
      examId: exam.id,
      candidateId: user.id,
      status: 'CREATED' as const,
      noticeAckedAt: null,
      startedAt: null,
      endedAt: null,
      lastSignalAt: null,
      riskScore: 0,
      signalCount: 0,
      flagCount: 0,
      nextExpectedSeq: 1,
      processedBatchIds: new Set<string>(),
    };
    mockDb.sessions.push(created);
    return HttpResponse.json(
      {
        sessionId: created.id,
        status: created.status,
        noticeVersion: exam.noticeVersion,
        noticeText: exam.noticeText,
        requiresAck: true,
      },
      { status: 201 },
    );
  }),

  http.post('/api/sessions/:sessionId/ack-notice', async ({ params, request }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'CANDIDATE') return apiError(403, 'FORBIDDEN', 'Candidate role required');

    const session = mockDb.sessions.find((s) => s.id === params.sessionId);
    if (!session) return apiError(404, 'NOT_FOUND', 'Session not found');
    if (session.candidateId !== user.id) return apiError(403, 'FORBIDDEN', 'Not your session');

    const exam = mockDb.exams.find((e) => e.id === session.examId);
    if (!exam) return apiError(404, 'NOT_FOUND', 'Exam not found');

    const body = (await request.json()) as { noticeVersion?: number };
    if (body.noticeVersion !== exam.noticeVersion) {
      return apiError(409, 'CONFLICT', 'Notice version mismatch. Refresh and review updated notice.');
    }

    const now = new Date().toISOString();
    session.noticeAckedAt = session.noticeAckedAt ?? now;
    session.startedAt = session.startedAt ?? now;
    session.status = 'ACTIVE';
    fakeStompBus.emitSessionEvent(session.examId, mockDb.toSessionSummary(session, false));
    return HttpResponse.json(mockDb.toSessionSummary(session, true));
  }),

  http.get('/api/sessions/:sessionId/paper', ({ params }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'CANDIDATE') return apiError(403, 'FORBIDDEN', 'Candidate role required');

    const session = mockDb.sessions.find((s) => s.id === params.sessionId);
    if (!session) return apiError(404, 'NOT_FOUND', 'Session not found');
    if (session.candidateId !== user.id) return apiError(403, 'FORBIDDEN', 'Not your session');
    if (!session.noticeAckedAt) {
      return apiError(403, 'NOTICE_NOT_ACKNOWLEDGED', 'Monitoring notice must be acknowledged first');
    }
    const exam = mockDb.exams.find((e) => e.id === session.examId);
    if (!exam) return apiError(404, 'NOT_FOUND', 'Exam not found');

    const endsAt =
      exam.endsAt ??
      new Date(Date.parse(session.startedAt ?? new Date().toISOString()) + exam.durationMinutes * 60_000).toISOString();

    return HttpResponse.json({
      examTitle: exam.title,
      durationMinutes: exam.durationMinutes,
      endsAt,
      questions: DEMO_QUESTIONS,
    });
  }),

  http.post('/api/sessions/:sessionId/signals', async ({ params, request }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'CANDIDATE') return apiError(403, 'FORBIDDEN', 'Candidate role required');

    const session = mockDb.sessions.find((s) => s.id === params.sessionId);
    if (!session) return apiError(404, 'NOT_FOUND', 'Session not found');
    if (session.candidateId !== user.id) return apiError(403, 'FORBIDDEN', 'Not your session');
    if (!session.noticeAckedAt) {
      return apiError(403, 'NOTICE_NOT_ACKNOWLEDGED', 'Monitoring notice must be acknowledged first');
    }
    if (session.status === 'ENDED' || session.status === 'ABANDONED') {
      return apiError(409, 'SESSION_CLOSED', 'Session is already closed');
    }

    const body = (await request.json()) as SignalBatchRequest;
    if (!body.batchId || !Array.isArray(body.signals)) {
      return apiError(400, 'VALIDATION_FAILED', 'Invalid signal batch payload');
    }
    if (body.signals.length > 100) {
      return apiError(413, 'PAYLOAD_TOO_LARGE', 'Max 100 signals per batch');
    }

    const res = mockDb.ingestSignals(session, body.batchId, body.signals);
    return HttpResponse.json(res, { status: 202 });
  }),

  http.post('/api/sessions/:sessionId/end', ({ params }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'CANDIDATE') return apiError(403, 'FORBIDDEN', 'Candidate role required');

    const session = mockDb.sessions.find((s) => s.id === params.sessionId);
    if (!session) return apiError(404, 'NOT_FOUND', 'Session not found');
    if (session.candidateId !== user.id) return apiError(403, 'FORBIDDEN', 'Not your session');

    if (session.status !== 'ENDED') {
      session.status = 'ENDED';
      session.endedAt = new Date().toISOString();
      fakeStompBus.emitSessionEvent(session.examId, mockDb.toSessionSummary(session, false));
    }
    return HttpResponse.json(mockDb.toSessionSummary(session, true));
  }),

  http.get('/api/sessions/:sessionId', ({ params }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    const session = mockDb.sessions.find((s) => s.id === params.sessionId);
    if (!session) return apiError(404, 'NOT_FOUND', 'Session not found');
    if (user.role === 'CANDIDATE' && session.candidateId !== user.id) {
      return apiError(403, 'FORBIDDEN', 'Cannot read another candidate session');
    }
    return HttpResponse.json(mockDb.toSessionSummary(session, user.role === 'CANDIDATE'));
  }),

  // Proctor endpoints
  http.get('/api/proctor/exams', () => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'PROCTOR' && user.role !== 'ADMIN') {
      return apiError(403, 'FORBIDDEN', 'Proctor or Admin role required');
    }

    const exams =
      user.role === 'ADMIN'
        ? mockDb.exams
        : mockDb.exams.filter((e) => mockDb.isAssigned(e.id, user.id, 'PROCTOR'));

    const rows = exams.map((exam) => {
      const sessions = mockDb.sessions.filter((s) => s.examId === exam.id);
      const flags = mockDb.flags.filter((f) => f.examId === exam.id);
      return {
        exam,
        sessionCount: sessions.length,
        activeSessionCount: sessions.filter((s) => s.status === 'ACTIVE').length,
        openFlagCount: flags.filter((f) => f.status === 'OPEN' || f.status === 'IN_REVIEW').length,
        highOpenFlagCount: flags.filter(
          (f) => (f.status === 'OPEN' || f.status === 'IN_REVIEW') && f.severity === 'HIGH',
        ).length,
      };
    });
    return HttpResponse.json(rows);
  }),

  http.get('/api/proctor/ws-info', () => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'PROCTOR' && user.role !== 'ADMIN') {
      return apiError(403, 'FORBIDDEN', 'Proctor or Admin role required');
    }
    return HttpResponse.json({
      endpoint: '/ws',
      sockjsEndpoint: '/ws-sockjs',
      topics: ['/topic/exams/{id}/flags', '/topic/exams/{id}/sessions'],
    });
  }),

  http.get('/api/proctor/sessions/:sessionId', ({ params }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'PROCTOR' && user.role !== 'ADMIN') {
      return apiError(403, 'FORBIDDEN', 'Proctor or Admin role required');
    }
    const session = mockDb.sessions.find((s) => s.id === params.sessionId);
    if (!session) return apiError(404, 'NOT_FOUND', 'Session not found');
    if (user.role === 'PROCTOR' && !mockDb.isAssigned(session.examId, user.id, 'PROCTOR')) {
      return apiError(403, 'NOT_ASSIGNED', 'Not assigned to this exam');
    }
    return HttpResponse.json(mockDb.toSessionSummary(session, false));
  }),

  http.get('/api/exams/:examId/sessions', ({ params, request }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'PROCTOR' && user.role !== 'ADMIN') {
      return apiError(403, 'FORBIDDEN', 'Proctor or Admin role required');
    }
    const exam = mockDb.exams.find((e) => e.id === params.examId);
    if (!exam) return apiError(404, 'NOT_FOUND', 'Exam not found');
    if (user.role === 'PROCTOR' && !mockDb.isAssigned(exam.id, user.id, 'PROCTOR')) {
      return apiError(403, 'NOT_ASSIGNED', 'Not assigned to this exam');
    }

    const url = new URL(request.url);
    const status = url.searchParams.get('status');
    const minRisk = Number(url.searchParams.get('minRisk') ?? 0);
    const q = (url.searchParams.get('q') ?? '').trim().toLowerCase();
    const sort = url.searchParams.get('sort') ?? 'risk,desc';

    let items = mockDb.sessions
      .filter((s) => s.examId === exam.id)
      .map((s) => mockDb.toSessionSummary(s, false));

    if (status) items = items.filter((s) => s.status === status);
    if (minRisk > 0) items = items.filter((s) => (s.riskScore ?? 0) >= minRisk);
    if (q) {
      items = items.filter(
        (s) =>
          s.candidate.username.toLowerCase().includes(q) ||
          s.candidate.displayName.toLowerCase().includes(q),
      );
    }

    if (sort === 'startedAt,desc') {
      items.sort((a, b) => Date.parse(b.startedAt ?? '') - Date.parse(a.startedAt ?? ''));
    } else {
      items.sort((a, b) => (b.riskScore ?? 0) - (a.riskScore ?? 0));
    }

    return HttpResponse.json(paginate(items, url));
  }),

  http.get('/api/exams/:examId/flags', ({ params, request }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'PROCTOR' && user.role !== 'ADMIN') {
      return apiError(403, 'FORBIDDEN', 'Proctor or Admin role required');
    }
    const exam = mockDb.exams.find((e) => e.id === params.examId);
    if (!exam) return apiError(404, 'NOT_FOUND', 'Exam not found');
    if (user.role === 'PROCTOR' && !mockDb.isAssigned(exam.id, user.id, 'PROCTOR')) {
      return apiError(403, 'NOT_ASSIGNED', 'Not assigned to this exam');
    }

    const url = new URL(request.url);
    const status = url.searchParams.get('status') as FlagStatus | null;
    const severity = url.searchParams.get('severity') as Severity | null;
    const sessionId = url.searchParams.get('sessionId');
    const sort = url.searchParams.get('sort') ?? 'createdAt,desc';

    let items = mockDb.flags.filter((f) => f.examId === exam.id);
    if (status) items = items.filter((f) => f.status === status);
    if (severity) items = items.filter((f) => f.severity === severity);
    if (sessionId) items = items.filter((f) => f.sessionId === sessionId);

    items = [...items];
    if (sort === 'score,desc') {
      items.sort((a, b) => b.score - a.score);
    } else {
      items.sort((a, b) => Date.parse(b.createdAt) - Date.parse(a.createdAt));
    }

    return HttpResponse.json(paginate(items, url));
  }),

  http.get('/api/flags/:flagId', ({ params }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'PROCTOR' && user.role !== 'ADMIN') {
      return apiError(403, 'FORBIDDEN', 'Proctor or Admin role required');
    }
    const flag = mockDb.flags.find((f) => f.id === params.flagId);
    if (!flag) return apiError(404, 'NOT_FOUND', 'Flag not found');
    if (user.role === 'PROCTOR' && !mockDb.isAssigned(flag.examId, user.id, 'PROCTOR')) {
      return apiError(403, 'NOT_ASSIGNED', 'Not assigned to this exam');
    }

    const sessionSignals = mockDb.signals
      .filter((s) => s.sessionId === flag.sessionId)
      .sort((a, b) => Date.parse(a.serverTime) - Date.parse(b.serverTime));

    const evidence = sessionSignals.filter((s) => s.flagId === flag.id);
    const context = sessionSignals.filter((s) => s.flagId !== flag.id).slice(-20);
    const reviews = mockDb.reviews.filter((r) => r.flagId === flag.id);

    return HttpResponse.json({ flag, evidence, context, reviews });
  }),

  http.patch('/api/flags/:flagId/review', async ({ params, request }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'PROCTOR' && user.role !== 'ADMIN') {
      return apiError(403, 'FORBIDDEN', 'Proctor or Admin role required');
    }
    const flag = mockDb.flags.find((f) => f.id === params.flagId);
    if (!flag) return apiError(404, 'NOT_FOUND', 'Flag not found');
    if (user.role === 'PROCTOR' && !mockDb.isAssigned(flag.examId, user.id, 'PROCTOR')) {
      return apiError(403, 'NOT_ASSIGNED', 'Not assigned to this exam');
    }

    const body = (await request.json()) as Partial<FlagReviewRequest>;
    if (!body.status || !['IN_REVIEW', 'CONFIRMED', 'DISMISSED'].includes(body.status)) {
      return apiError(400, 'VALIDATION_FAILED', 'Invalid status');
    }
    if ((body.status === 'CONFIRMED' || body.status === 'DISMISSED') && (!body.note || body.note.trim().length === 0)) {
      return apiError(400, 'VALIDATION_FAILED', 'A review note is required when confirming or dismissing a flag', [
        { field: 'note', issue: 'Note is required for CONFIRMED or DISMISSED' },
      ]);
    }
    if (!mockDb.computeNextReviewStatusAllowed(flag.status, body.status, body.note)) {
      return apiError(409, 'CONFLICT', `Cannot transition flag from ${flag.status} to ${body.status}`);
    }

    const now = new Date().toISOString();
    flag.status = body.status;
    flag.updatedAt = now;

    const review = {
      id: crypto.randomUUID(),
      flagId: flag.id,
      reviewer: { id: user.id, username: user.username, displayName: user.displayName },
      statusSet: body.status,
      note: body.note?.trim() || null,
      createdAt: now,
    };
    mockDb.reviews.push(review);
    mockDb.addAudit(user.username, 'FLAG_REVIEWED', 'Flag', flag.id, `Set ${body.status}`);
    fakeStompBus.emitFlagEvent('FLAG_REVIEWED', flag.examId, flag);

    return HttpResponse.json({ flag, review });
  }),

  http.post('/api/flags/:flagId/notes', async ({ params, request }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'PROCTOR' && user.role !== 'ADMIN') {
      return apiError(403, 'FORBIDDEN', 'Proctor or Admin role required');
    }
    const flag = mockDb.flags.find((f) => f.id === params.flagId);
    if (!flag) return apiError(404, 'NOT_FOUND', 'Flag not found');

    const body = (await request.json()) as { note?: string };
    if (!body.note || body.note.trim().length === 0) {
      return apiError(400, 'VALIDATION_FAILED', 'Note text is required', [
        { field: 'note', issue: 'Note cannot be empty' },
      ]);
    }

    const review = {
      id: crypto.randomUUID(),
      flagId: flag.id,
      reviewer: { id: user.id, username: user.username, displayName: user.displayName },
      statusSet: flag.status,
      note: body.note.trim(),
      createdAt: new Date().toISOString(),
    };
    mockDb.reviews.push(review);
    return HttpResponse.json(review, { status: 201 });
  }),

  http.get('/api/flags/:flagId/reviews', ({ params }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'PROCTOR' && user.role !== 'ADMIN') {
      return apiError(403, 'FORBIDDEN', 'Proctor or Admin role required');
    }
    return HttpResponse.json(mockDb.reviews.filter((r) => r.flagId === params.flagId));
  }),

  http.get('/api/sessions/:sessionId/timeline', ({ params, request }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'PROCTOR' && user.role !== 'ADMIN') {
      return apiError(403, 'FORBIDDEN', 'Proctor or Admin role required');
    }
    const session = mockDb.sessions.find((s) => s.id === params.sessionId);
    if (!session) return apiError(404, 'NOT_FOUND', 'Session not found');
    if (user.role === 'PROCTOR' && !mockDb.isAssigned(session.examId, user.id, 'PROCTOR')) {
      return apiError(403, 'NOT_ASSIGNED', 'Not assigned to this exam');
    }

    const url = new URL(request.url);
    const includeBenign = url.searchParams.get('includeBenign') === 'true';
    const from = url.searchParams.get('from');
    const to = url.searchParams.get('to');

    let items = mockDb.getTimeline(session.id, includeBenign);
    if (from) items = items.filter((item) => Date.parse(item.at) >= Date.parse(from));
    if (to) items = items.filter((item) => Date.parse(item.at) <= Date.parse(to));

    return HttpResponse.json(items);
  }),

  http.get('/api/exams/:examId/export/flags.csv', ({ params }) => {
    const { error, user } = requireAuth();
    if (error || !user) return error!;
    if (user.role !== 'PROCTOR' && user.role !== 'ADMIN') {
      return apiError(403, 'FORBIDDEN', 'Proctor or Admin role required');
    }
    const flags = mockDb.flags.filter((f) => f.examId === params.examId);
    const header = 'flagId,candidate,severity,score,ruleId,status,firstSignalAt,lastSignalAt,reviewNote';
    const lines = flags.map((f) => {
      const latestReview = [...mockDb.reviews].reverse().find((r) => r.flagId === f.id);
      const note = (latestReview?.note ?? '').replace(/"/g, '""');
      return `${f.id},"${f.candidate.username}",${f.severity},${f.score},${f.ruleId},${f.status},${f.firstSignalAt},${f.lastSignalAt},"${note}"`;
    });
    return new HttpResponse([header, ...lines].join('\n'), {
      status: 200,
      headers: { 'Content-Type': 'text/csv; charset=utf-8' },
    });
  }),
];
