import { useEffect, useMemo, useRef, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import { useMutation, useQuery } from '@tanstack/react-query';
import { CheckCircle2, Clock, Eye, Send } from 'lucide-react';
import { apiClient, ApiClientError } from '../../api/client';
import type { ExamPaperResponse, SessionSummaryDto } from '../../api/types';
import { ExamCollector, type CollectorStats } from '../../collector/ExamCollector';
import { DemoPanel } from '../../components/DemoPanel';
import { ErrorState, LoadingState } from '../../components/FeedbackStates';

function formatCountdown(msRemaining: number): string {
  const totalSec = Math.max(0, Math.floor(msRemaining / 1000));
  const hrs = Math.floor(totalSec / 3600);
  const mins = Math.floor((totalSec % 3600) / 60);
  const secs = totalSec % 60;
  const pad = (n: number) => String(n).padStart(2, '0');
  return hrs > 0 ? `${pad(hrs)}:${pad(mins)}:${pad(secs)}` : `${pad(mins)}:${pad(secs)}`;
}

export function CandidateExamPage() {
  const { id: sessionId } = useParams<{ id: string }>();
  const location = useLocation();
  const navigate = useNavigate();
  const examRootRef = useRef<HTMLDivElement | null>(null);
  const collectorRef = useRef<ExamCollector | null>(null);

  const [examRootEl, setExamRootEl] = useState<HTMLDivElement | null>(null);
  const [collectorInstance, setCollectorInstance] = useState<ExamCollector | null>(null);
  const [collectorStats, setCollectorStats] = useState<CollectorStats>({
    queuedCount: 0,
    sentCount: 0,
    lastFlushAt: null,
    lastError: null,
    stopped: false,
  });
  const [collectorFatalMsg, setCollectorFatalMsg] = useState<string | null>(null);

  const [answers, setAnswers] = useState<Record<string, string>>({});
  const [showNoticeModal, setShowNoticeModal] = useState(false);
  const [endedSession, setEndedSession] = useState<SessionSummaryDto | null>(null);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [nowMs, setNowMs] = useState(() => Date.now());

  const showDemoPanel = useMemo(() => {
    const params = new URLSearchParams(location.search);
    return params.get('demo') === '1' || import.meta.env.VITE_DEMO === 'true';
  }, [location.search]);

  const paperQuery = useQuery({
    queryKey: ['exam-paper', sessionId],
    enabled: Boolean(sessionId),
    retry: false,
    queryFn: () => apiClient.get<ExamPaperResponse>(`/api/sessions/${sessionId}/paper`),
  });

  useEffect(() => {
    if (
      paperQuery.error instanceof ApiClientError &&
      paperQuery.error.code === 'NOTICE_NOT_ACKNOWLEDGED'
    ) {
      navigate(`/candidate/session/${sessionId}/notice`, { replace: true });
    }
  }, [paperQuery.error, navigate, sessionId]);

  useEffect(() => {
    if (!paperQuery.data || !sessionId || !examRootEl || endedSession) return;

    const collector = new ExamCollector({
      sessionId,
      examRoot: examRootEl,
      onStats: setCollectorStats,
      onFatalError: (err) => {
        setCollectorFatalMsg(`${err.code}: ${err.message}`);
        if (err.code === 'NOTICE_NOT_ACKNOWLEDGED') {
          navigate(`/candidate/session/${sessionId}/notice`, { replace: true });
        }
      },
    });

    collectorRef.current = collector;
    setCollectorInstance(collector);
    collector.start();

    return () => {
      collector.stop(false);
      collectorRef.current = null;
      setCollectorInstance(null);
    };
  }, [paperQuery.data, sessionId, examRootEl, endedSession, navigate]);

  const targetEndMs = useMemo(() => {
    if (!paperQuery.data) return null;
    if (paperQuery.data.endsAt) {
      const parsed = Date.parse(paperQuery.data.endsAt);
      if (Number.isFinite(parsed)) return parsed;
    }
    return Date.now() + paperQuery.data.durationMinutes * 60_000;
  }, [paperQuery.data]);

  useEffect(() => {
    if (!targetEndMs || endedSession) return;
    const id = window.setInterval(() => setNowMs(Date.now()), 1000);
    return () => window.clearInterval(id);
  }, [targetEndMs, endedSession]);

  const endMutation = useMutation({
    mutationFn: async () => {
      if (collectorRef.current) {
        await collectorRef.current.flush();
        collectorRef.current.stop(false);
      }
      return apiClient.post<SessionSummaryDto>(`/api/sessions/${sessionId}/end`);
    },
    onSuccess: (summary) => {
      setEndedSession(summary);
    },
    onError: (err) => {
      setSubmitError(err instanceof ApiClientError ? err.message : 'Unable to end exam session.');
    },
  });

  if (paperQuery.isLoading) {
    return <LoadingState message="Loading exam paper..." />;
  }

  if (paperQuery.isError) {
    return (
      <ErrorState
        message={
          paperQuery.error instanceof Error ? paperQuery.error.message : 'Failed to load exam paper.'
        }
        onRetry={() => void paperQuery.refetch()}
      />
    );
  }

  if (!paperQuery.data) return null;

  if (endedSession) {
    return (
      <div className="card" style={{ maxWidth: 620, margin: '1.5rem auto', textAlign: 'center', padding: '2rem' }}>
        <CheckCircle2 size={36} color="#15803d" aria-hidden="true" style={{ marginBottom: '0.6rem' }} />
        <h1 className="page-title">Exam Session Submitted</h1>
        <p style={{ color: 'var(--text-muted)', margin: '0.5rem 0 1.25rem' }}>
          Your answers for <strong>{paperQuery.data.examTitle}</strong> have been recorded and page-integrity monitoring has stopped.
        </p>
        <Link to="/candidate/exams" className="btn btn-primary">
          Return to My Exams
        </Link>
      </div>
    );
  }

  const remainingMs = targetEndMs ? Math.max(0, targetEndMs - nowMs) : paperQuery.data.durationMinutes * 60_000;
  const answeredCount = Object.keys(answers).length;

  return (
    <div>
      {collectorFatalMsg && (
        <div className="alert alert-error" role="alert">
          Monitoring stopped: {collectorFatalMsg}
        </div>
      )}

      <div
        ref={(node) => {
          examRootRef.current = node;
          setExamRootEl(node);
        }}
        id="exam-root"
      >
        <div
          className="alert alert-info"
          data-exam-ui="banner"
          style={{
            display: 'flex',
            flexWrap: 'wrap',
            alignItems: 'center',
            justifyContent: 'space-between',
            gap: '0.75rem',
          }}
        >
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
            <Eye size={16} aria-hidden="true" />
            <span>
              <strong>Page integrity monitoring is on</strong>{' '}
              <button
                type="button"
                className="btn btn-sm"
                data-exam-ui="notice-btn"
                onClick={() => setShowNoticeModal(true)}
              >
                (see notice)
              </button>
            </span>
          </div>

          <div style={{ display: 'flex', alignItems: 'center', gap: '0.75rem' }}>
            <span className="pill pill-blue" aria-label="Time remaining">
              <Clock size={13} aria-hidden="true" />
              <span>{formatCountdown(remainingMs)}</span>
            </span>
            <span style={{ fontSize: '0.85rem' }}>
              Answered {answeredCount}/{paperQuery.data.questions.length}
            </span>
          </div>
        </div>

        {submitError && (
          <div className="alert alert-error" role="alert" data-exam-ui="error-banner">
            {submitError}
          </div>
        )}

        <div className="card" data-exam-protected="true" id="exam-questions-container">
          <div className="page-header">
            <div>
              <h1 className="page-title">{paperQuery.data.examTitle}</h1>
              <p className="page-subtitle">
                Answer all {paperQuery.data.questions.length} questions, then submit your exam.
              </p>
            </div>
            <button
              type="button"
              className="btn btn-primary"
              disabled={endMutation.isPending}
              onClick={() => {
                setSubmitError(null);
                endMutation.mutate();
              }}
            >
              <Send size={15} aria-hidden="true" />
              <span>{endMutation.isPending ? 'Submitting...' : 'Submit & End Exam'}</span>
            </button>
          </div>

          <ol style={{ margin: 0, paddingLeft: '1.25rem', display: 'flex', flexDirection: 'column', gap: '1.25rem' }}>
            {paperQuery.data.questions.map((q) => (
              <li key={q.id} style={{ paddingBottom: '1rem', borderBottom: '1px solid var(--border)' }}>
                <fieldset style={{ border: 'none', margin: 0, padding: 0 }}>
                  <legend style={{ fontWeight: 600, marginBottom: '0.6rem' }}>{q.text}</legend>
                  <div style={{ display: 'flex', flexDirection: 'column', gap: '0.45rem' }}>
                    {q.options.map((opt) => (
                      <label
                        key={opt}
                        style={{
                          display: 'flex',
                          alignItems: 'center',
                          gap: '0.55rem',
                          padding: '0.5rem 0.7rem',
                          border: '1px solid var(--border)',
                          borderRadius: 7,
                          cursor: 'pointer',
                          background: answers[q.id] === opt ? 'var(--primary-soft)' : 'var(--surface)',
                        }}
                      >
                        <input
                          type="radio"
                          name={`question-${q.id}`}
                          value={opt}
                          checked={answers[q.id] === opt}
                          onChange={() => setAnswers((prev) => ({ ...prev, [q.id]: opt }))}
                        />
                        <span>{opt}</span>
                      </label>
                    ))}
                  </div>
                </fieldset>
              </li>
            ))}
          </ol>
        </div>

        {showNoticeModal && (
          <div className="modal-backdrop" role="dialog" aria-modal="true" aria-label="Monitoring notice summary" data-exam-ui="notice-modal">
            <div className="modal-panel" data-exam-ui="notice-modal-panel">
              <h2 style={{ marginTop: 0 }}>Monitoring Notice Summary</h2>
              <p>
                This session collects only first-party page-integrity signals inside this exam page (tab visibility, window focus, fullscreen exits, and unexpected DOM elements or protected attribute changes).
              </p>
              <p style={{ color: 'var(--text-muted)' }}>
                No keystrokes, clipboard contents, screenshots, or other browser tabs are ever collected.
              </p>
              <button type="button" className="btn btn-primary" onClick={() => setShowNoticeModal(false)}>
                Close
              </button>
            </div>
          </div>
        )}
      </div>

      {showDemoPanel && (
        <DemoPanel
          collector={collectorInstance}
          examRoot={examRootEl}
          stats={collectorStats}
        />
      )}
    </div>
  );
}
