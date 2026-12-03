import type { ExamStatus, FlagStatus, SessionStatus } from '../api/types';

export function ExamStatusBadge({ status }: { status: ExamStatus }) {
  const cls =
    status === 'ACTIVE'
      ? 'pill pill-green'
      : status === 'DRAFT'
        ? 'pill pill-amber'
        : 'pill';
  return <span className={cls}>{status}</span>;
}

export function SessionStatusBadge({ status }: { status: SessionStatus }) {
  const cls =
    status === 'ACTIVE'
      ? 'pill pill-green'
      : status === 'CREATED'
        ? 'pill pill-blue'
        : status === 'ABANDONED'
          ? 'pill pill-amber'
          : 'pill';
  return <span className={cls}>{status}</span>;
}

export function FlagStatusBadge({ status }: { status: FlagStatus }) {
  const cls =
    status === 'OPEN'
      ? 'pill pill-red'
      : status === 'IN_REVIEW'
        ? 'pill pill-amber'
        : status === 'CONFIRMED'
          ? 'pill pill-blue'
          : 'pill pill-green';
  return <span className={cls}>{status.replace('_', ' ')}</span>;
}
