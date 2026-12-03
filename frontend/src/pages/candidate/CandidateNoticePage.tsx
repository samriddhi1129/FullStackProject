import { useState } from 'react';
import { useLocation, useNavigate, useParams } from 'react-router-dom';
import { useMutation, useQuery } from '@tanstack/react-query';
import { CheckSquare, ShieldAlert, ShieldCheck } from 'lucide-react';
import { apiClient, ApiClientError } from '../../api/client';
import type { ExamDto, SessionSummaryDto } from '../../api/types';
import { ErrorState, LoadingState } from '../../components/FeedbackStates';

interface NoticeLocationState {
  noticeVersion?: number;
  noticeText?: string;
}

export function CandidateNoticePage() {
  const { id: sessionId } = useParams<{ id: string }>();
  const location = useLocation();
  const navigate = useNavigate();
  const state = (location.state as NoticeLocationState | null) ?? null;

  const [accepted, setAccepted] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const fallbackQuery = useQuery({
    queryKey: ['candidate-notice-fallback', sessionId],
    enabled: Boolean(sessionId) && (!state?.noticeText || state.noticeVersion === undefined),
    queryFn: async () => {
      const session = await apiClient.get<SessionSummaryDto>(`/api/sessions/${sessionId}`);
      const exam = await apiClient.get<ExamDto>(`/api/exams/${session.examId}`);
      return { session, exam };
    },
  });

  const noticeVersion = state?.noticeVersion ?? fallbackQuery.data?.exam.noticeVersion;
  const noticeText = state?.noticeText ?? fallbackQuery.data?.exam.noticeText;

  const ackMutation = useMutation({
    mutationFn: (version: number) =>
      apiClient.post<SessionSummaryDto>(`/api/sessions/${sessionId}/ack-notice`, {
        noticeVersion: version,
      }),
    onSuccess: () => {
      navigate(`/candidate/session/${sessionId}/exam`, { replace: true });
    },
    onError: (err) => {
      if (err instanceof ApiClientError && err.status === 409) {
        setErrorMsg('The monitoring notice was updated. Reloading the latest notice...');
        void fallbackQuery.refetch();
      } else if (err instanceof ApiClientError) {
        setErrorMsg(err.message);
      } else {
        setErrorMsg('Unable to acknowledge notice.');
      }
    },
  });

  if (fallbackQuery.isLoading && !noticeText) {
    return <LoadingState message="Loading monitoring notice..." />;
  }

  if (fallbackQuery.isError && !noticeText) {
    return (
      <ErrorState
        message={
          fallbackQuery.error instanceof Error
            ? fallbackQuery.error.message
            : 'Failed to load monitoring notice.'
        }
        onRetry={() => void fallbackQuery.refetch()}
      />
    );
  }

  return (
    <div style={{ maxWidth: 760, margin: '0 auto' }}>
      <div className="card">
        <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem', marginBottom: '0.75rem' }}>
          <ShieldCheck size={22} color="#1d4ed8" aria-hidden="true" />
          <h1 className="page-title">Page-Integrity Monitoring Notice</h1>
        </div>
        <p className="page-subtitle" style={{ marginBottom: '1.25rem' }}>
          Please review what this exam page observes before starting. You must acknowledge this notice to continue.
        </p>

        {errorMsg && (
          <div className="alert alert-error" role="alert">
            {errorMsg}
          </div>
        )}

        <section
          aria-label="Official exam notice"
          style={{
            background: 'var(--surface-muted)',
            border: '1px solid var(--border)',
            borderRadius: 8,
            padding: '1rem',
            marginBottom: '1.25rem',
          }}
        >
          <div style={{ fontSize: '0.78rem', fontWeight: 700, color: 'var(--text-muted)', marginBottom: '0.35rem' }}>
            EXAM NOTICE (VERSION {noticeVersion ?? 1})
          </div>
          <p style={{ margin: 0, whiteSpace: 'pre-wrap' }}>{noticeText}</p>
        </section>

        <div className="grid-2" style={{ marginBottom: '1.25rem' }}>
          <div className="alert alert-info" style={{ marginBottom: 0 }}>
            <div style={{ fontWeight: 700, marginBottom: '0.4rem', display: 'flex', alignItems: 'center', gap: '0.4rem' }}>
              <CheckSquare size={16} aria-hidden="true" />
              <span>What IS collected</span>
            </div>
            <ul style={{ margin: 0, paddingLeft: '1.15rem', fontSize: '0.875rem' }}>
              <li>Visibility changes (when this exam tab is hidden or shown)</li>
              <li>Window focus and fullscreen exits on this exam tab</li>
              <li>Unexpected elements or protected attribute changes inside this exam page</li>
            </ul>
          </div>

          <div className="alert alert-success" style={{ marginBottom: 0 }}>
            <div style={{ fontWeight: 700, marginBottom: '0.4rem', display: 'flex', alignItems: 'center', gap: '0.4rem' }}>
              <ShieldAlert size={16} aria-hidden="true" />
              <span>What is NOT collected</span>
            </div>
            <ul style={{ margin: 0, paddingLeft: '1.15rem', fontSize: '0.875rem' }}>
              <li>No keystrokes or typed text values</li>
              <li>No clipboard contents or screenshots</li>
              <li>No other browser tabs, URLs, or anything outside this exam page</li>
            </ul>
          </div>
        </div>

        <label
          style={{
            display: 'flex',
            alignItems: 'flex-start',
            gap: '0.6rem',
            padding: '0.85rem',
            border: '1px solid var(--border)',
            borderRadius: 8,
            cursor: 'pointer',
            marginBottom: '1rem',
          }}
        >
          <input
            type="checkbox"
            checked={accepted}
            onChange={(e) => setAccepted(e.target.checked)}
            style={{ marginTop: '0.2rem' }}
          />
          <span style={{ fontSize: '0.92rem', fontWeight: 500 }}>
            I understand what signals are collected on this exam page and that any automated flags are advisory cues for human review only.
          </span>
        </label>

        <div style={{ display: 'flex', gap: '0.75rem', flexWrap: 'wrap' }}>
          <button
            type="button"
            className="btn btn-primary"
            disabled={!accepted || noticeVersion === undefined || ackMutation.isPending}
            onClick={() => {
              if (noticeVersion !== undefined) {
                setErrorMsg(null);
                ackMutation.mutate(noticeVersion);
              }
            }}
          >
            {ackMutation.isPending ? 'Starting...' : 'I understand, start'}
          </button>
          <button
            type="button"
            className="btn"
            onClick={() => navigate('/candidate/exams')}
          >
            Back to exams
          </button>
        </div>
      </div>
    </div>
  );
}
