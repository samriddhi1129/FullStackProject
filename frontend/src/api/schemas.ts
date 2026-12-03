import { z } from 'zod';

export const RoleSchema = z.enum(['ADMIN', 'PROCTOR', 'CANDIDATE']);
export const ExamStatusSchema = z.enum(['DRAFT', 'ACTIVE', 'ENDED']);
export const SessionStatusSchema = z.enum(['CREATED', 'ACTIVE', 'ENDED', 'ABANDONED']);
export const SeveritySchema = z.enum(['NONE', 'LOW', 'MEDIUM', 'HIGH']);
export const FlagStatusSchema = z.enum(['OPEN', 'IN_REVIEW', 'CONFIRMED', 'DISMISSED']);

export const AuthUserSchema = z.object({
  id: z.string(),
  username: z.string(),
  displayName: z.string(),
  role: RoleSchema,
});

export const UserRefSchema = z.object({
  id: z.string(),
  username: z.string(),
  displayName: z.string(),
});

export const ExamSchema = z.object({
  id: z.string(),
  title: z.string(),
  description: z.string().nullable().optional().transform((v) => v ?? null),
  status: ExamStatusSchema,
  startsAt: z.string().nullable().optional().transform((v) => v ?? null),
  endsAt: z.string().nullable().optional().transform((v) => v ?? null),
  durationMinutes: z.number(),
  noticeVersion: z.number(),
  noticeText: z.string(),
  createdAt: z.string(),
});

export const FlagSchema = z.object({
  id: z.string(),
  sessionId: z.string(),
  examId: z.string(),
  candidate: UserRefSchema,
  ruleId: z.string(),
  severity: SeveritySchema,
  score: z.number(),
  status: FlagStatusSchema,
  title: z.string(),
  summary: z.string(),
  advisory: z.literal(true),
  firstSignalAt: z.string(),
  lastSignalAt: z.string(),
  signalCount: z.number(),
  createdAt: z.string(),
  updatedAt: z.string(),
});

export const SessionSummarySchema = z.object({
  id: z.string(),
  examId: z.string(),
  candidate: UserRefSchema,
  status: SessionStatusSchema,
  startedAt: z.string().nullable(),
  endedAt: z.string().nullable(),
  lastSignalAt: z.string().nullable(),
  riskScore: z.number().nullable(),
  signalCount: z.number(),
  flagCount: z.number().nullable(),
  maxSeverity: SeveritySchema.nullable(),
});

export const WsEventEnvelopeSchema = z.object({
  type: z.enum(['FLAG_CREATED', 'FLAG_UPDATED', 'FLAG_REVIEWED', 'SESSION_UPDATED']),
  examId: z.string(),
  at: z.string(),
  flag: FlagSchema.nullable().optional(),
  session: SessionSummarySchema.nullable().optional(),
});

export function pagedSchema<T extends z.ZodTypeAny>(itemSchema: T) {
  return z.object({
    items: z.array(itemSchema),
    page: z.number(),
    size: z.number(),
    total: z.number(),
  });
}
