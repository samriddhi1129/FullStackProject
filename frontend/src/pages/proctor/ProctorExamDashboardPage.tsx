import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Bell, BellOff, Download, ExternalLink, Volume2, VolumeX } from 'lucide-react';
import { apiClient } from '../../api/client';
import type {
  ExamDto,
  FlagDto,
  FlagStatus,
  PagedResponse,
  SessionSummaryDto,
  Severity,
} from '../../api/types';
import { subscribeToExamTopics } from '../../api/wsClient';
import { EmptyState, ErrorState, LoadingState } from '../../components/FeedbackStates';
import { AdvisoryCueLabel, SeverityBadge } from '../../components/SeverityBadge';
import { ExamStatusBadge, FlagStatusBadge, SessionStatusBadge } from '../../components/StatusBadge';
import type { WsConnectionStatus } from '../../mocks/fakeStomp';

function playSubtleBeep() {
  try {
    const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
    if (!AudioCtx) return;
    const ctx = new AudioCtx();
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.frequency.value = 660;
    gain.gain.value = 0.04;
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start();
    osc.stop(ctx.currentTime + 0.12);
  } catch {
    // Ignore audio unavailability
  }
}

export function ProctorExamDashboardPage({
  onWsStatusChange,
}: {
  onWsStatusChange: (status: WsConnectionStatus) => void;
}) {
  const { id: examId } = useParams<{ id: string }>();
  const queryClient = useQueryClient();

  const [flagStatus, setFlagStatus] = useState<string>('');
  const [flagSeverity, setFlagSeverity] = useState<string>('');
  const [flagSort, setFlagSort] = useState<'createdAt,desc' | 'score,desc'>('createdAt,desc');
  const [selectedSessionId, setSelectedSessionId] = useState<string>('');

  const [sessionSearch, setSessionSearch] = useState('');
  const [sessionStatus, setSessionStatus] = useState('');
  const [sessionSort, setSessionSort] = useState<'risk,desc' | 'startedAt,desc'>('risk,desc');

  const [localWsStatus, setLocalWsStatus] = useState<WsConnectionStatus>('connecting');
  const [unreadCount, setUnreadCount] = useState(0);
  const [newFlagIds, setNewFlagIds] = useState<Set<string>>(() => new Set());
  const [soundEnabled, setSoundEnabled] = useState(false);
  const [liveAnnouncement, setLiveAnnouncement] = useState('');
  const [exportError, setExportError] = useState<string | null>(null);

  const soundRef = useRef(soundEnabled);
  soundRef.current = soundEnabled;

  const examQuery = useQuery({
    queryKey: ['exam', examId],
    enabled: Boolean(examId),
    queryFn: () => apiClient.get<ExamDto>(`/api/exams/${examId}`),
  });

  const flagsQueryKey = useMemo(
    () => ['proctor-flags', examId, flagStatus, flagSeverity, selectedSessionId, flagSort],
    [examId, flagStatus, flagSeverity, selectedSessionId, flagSort],
  );

  const flagsQuery = useQuery({
    queryKey: flagsQueryKey,
    enabled: Boolean(examId),
    queryFn: () => {
      const qs = new URLSearchParams();
      if (flagStatus) qs.set('status', flagStatus);
      if (flagSeverity) qs.set('severity', flagSeverity);
      if (selectedSessionId) qs.set('sessionId', selectedSessionId);
      qs.set('sort', flagSort);
      qs.set('size', '50');
      return apiClient.get<PagedResponse<FlagDto>>(`/api/exams/${examId}/flags?${qs.toString()}`);
    },
  });

  const sessionsQueryKey = useMemo(
    () => ['proctor-sessions', examId, sessionStatus, sessionSearch, sessionSort],
    [examId, sessionStatus, sessionSearch, sessionSort],
  );

  const sessionsQuery = useQuery({
    queryKey: sessionsQueryKey,
    enabled: Boolean(examId),
    queryFn: () => {
      const qs = new URLSearchParams();
      if (sessionStatus) qs.set('status', sessionStatus);
      if (sessionSearch.trim()) qs.set('q', sessionSearch.trim());
      qs.set('sort', sessionSort);
      qs.set('size', '50');
      return apiClient.get<PagedResponse<SessionSummaryDto>>(
        `/api/exams/${examId}/sessions?${qs.toString()}`,
      );
    },
  });

  const refetchAll = useCallback(() => {
    void queryClient.invalidateQueries({ queryKey: ['proctor-flags', examId] });
    void queryClient.invalidateQueries({ queryKey: ['proctor-sessions', examId] });
  }, [queryClient, examId]);

  useEffect(() => {
    if (!examId) return;

    const sub = subscribeToExamTopics(examId, {
      onStatusChange: (status) => {
        setLocalWsStatus(status);
        onWsStatusChange(status);
      },
      onReconnect: () => {
        refetchAll();
      },
      onEvent: (event) => {
        if (event.flag && (event.type === 'FLAG_CREATED' || event.type === 'FLAG_UPDATED' || event.type === 'FLAG_REVIEWED')) {
          const incoming = event.flag;
          queryClient.setQueriesData<PagedResponse<FlagDto>>(
            { queryKey: ['proctor-flags', examId] },
            (old) => {
              if (!old) return old;
              const matchesStatus = !flagStatus || incoming.status === (flagStatus as FlagStatus);
              const matchesSeverity = !flagSeverity || incoming.severity === (flagSeverity as Severity);
              const matchesSession = !selectedSessionId || incoming.sessionId === selectedSessionId;
              const existingIdx = old.items.findIndex((f) => f.id === incoming.id);

              if (!matchesStatus || !matchesSeverity || !matchesSession) {
                if (existingIdx === -1) return old;
                return {
                  ...old,
                  items: old.items.filter((f) => f.id !== incoming.id),
                  total: Math.max(0, old.total - 1),
                };
              }

              const nextItems =
                existingIdx >= 0
                  ? old.items.map((f) => (f.id === incoming.id ? incoming : f))
                  : [incoming, ...old.items];

              if (flagSort === 'score,desc') {
                nextItems.sort((a, b) => b.score - a.score);
              } else {
                nextItems.sort((a, b) => Date.parse(b.createdAt) - Date.parse(a.createdAt));
              }

              return {
                ...old,
                items: nextItems,
                total: existingIdx >= 0 ? old.total : old.total + 1,
              };
            },
          );

          if (event.type === 'FLAG_CREATED') {
            setUnreadCount((c) => c + 1);
            setNewFlagIds((prev) => new Set(prev).add(incoming.id));
            setLiveAnnouncement(
              `New ${incoming.severity} review cue for ${incoming.candidate.displayName}: ${incoming.title}`,
            );
            if (soundRef.current) {
              playSubtleBeep();
            }
          }
        }

        if (event.type === 'SESSION_UPDATED' && event.session) {
          const updatedSession = event.session;
          queryClient.setQueriesData<PagedResponse<SessionSummaryDto>>(
            { queryKey: ['proctor-sessions', examId] },
            (old) => {
              if (!old) return old;
              const exists = old.items.some((s) => s.id === updatedSession.id);
              const nextItems = exists
                ? old.items.map((s) => (s.id === updatedSession.id ? updatedSession : s))
                : [updatedSession, ...old.items];
              return {
                ...old,
                items: nextItems,
                total: exists ? old.total : old.total + 1,
              };
            },
          );
        }
      },
    });

    return () => {
      sub.disconnect();
      onWsStatusChange('disconnected');
    };
  }, [examId, flagSeverity, flagSort, flagStatus, onWsStatusChange, queryClient, refetchAll, selectedSessionId]);

  const handleExportCsv = async () => {
    if (!examId) return;
    setExportError(null);
    try {
      const csv = await apiClient.get<string>(`/api/exams/${examId}/export/flags.csv`);
      const blob = new Blob([csv], { type: 'text/csv;charset=utf-8' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `exam-${examId}-flags.csv`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
    } catch (err) {
      setExportError(err instanceof Error ? err.message : 'Unable to export CSV.');
    }
  };

  if (examQuery.isLoading) return <LoadingState message="Loading live dashboard..." />;
  if (examQuery.isError) {
    return (
      <ErrorState
        message={examQuery.error instanceof Error ? examQuery.error.message : 'Unable to load exam.'}
        onRetry={() => void examQuery.refetch()}
      />
    );
  }
  if (!examQuery.data) return null;

  const exam = examQuery.data;

  return (
    <div>
      <div aria-live="polite" className="sr-only">
        {liveAnnouncement}
      </div>

      <div className="page-header">
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem', flexWrap: 'wrap' }}>
            <h1 className="page-title">{exam.title}</h1>
            <ExamStatusBadge status={exam.status} />
            <AdvisoryCueLabel />
            <span
              className={
                localWsStatus === 'connected'
                  ? 'pill pill-green'
                  : localWsStatus === 'error'
                    ? 'pill pill-red'
                    : 'pill pill-amber'
              }
            >
              Live feed: {localWsStatus}
            </span>
          </div>
          <p className="page-subtitle">
            Live advisory flags and session risk overview for proctor human review.
          </p>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', flexWrap: 'wrap' }}>
          <button
            type="button"
            className="btn btn-sm"
            aria-pressed={soundEnabled}
            onClick={() => setSoundEnabled((v) => !v)}
          >
            {soundEnabled ? <Volume2 size={14} aria-hidden="true" /> : <VolumeX size={14} aria-hidden="true" />}
            <span>Sound: {soundEnabled ? 'On' : 'Off'}</span>
          </button>

          <button type="button" className="btn btn-sm" onClick={handleExportCsv}>
            <Download size={14} aria-hidden="true" />
            <span>Export CSV</span>
          </button>
        </div>
      </div>

      {exportError && (
        <div className="alert alert-error" role="alert">
          {exportError}
        </div>
      )}

      <div className="proctor-split">
        {/* Left: Flag Feed */}
        <section className="card" aria-label="Live Flag Feed">
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '0.5rem', marginBottom: '0.75rem', flexWrap: 'wrap' }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
              <h2 style={{ margin: 0, fontSize: '1.05rem' }}>Advisory Flags Feed</h2>
              {unreadCount > 0 ? (
                <button
                  type="button"
                  className="pill pill-red"
                  style={{ cursor: 'pointer' }}
                  onClick={() => {
                    setUnreadCount(0);
                    setNewFlagIds(new Set());
                  }}
                >
                  <Bell size={12} aria-hidden="true" />
                  <span>{unreadCount} new (clear)</span>
                </button>
              ) : (
                <span className="pill">
                  <BellOff size={12} aria-hidden="true" />
                  <span>0 unread</span>
                </span>
              )}
            </div>

            {selectedSessionId && (
              <button
                type="button"
                className="btn btn-sm"
                onClick={() => setSelectedSessionId('')}
              >
                Clear session filter
              </button>
            )}
          </div>

          <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap', marginBottom: '1rem' }}>
            <select
              aria-label="Filter flags by status"
              className="select"
              style={{ width: 'auto' }}
              value={flagStatus}
              onChange={(e) => setFlagStatus(e.target.value)}
            >
              <option value="">All statuses</option>
              <option value="OPEN">OPEN</option>
              <option value="IN_REVIEW">IN REVIEW</option>
              <option value="CONFIRMED">CONFIRMED</option>
              <option value="DISMISSED">DISMISSED</option>
            </select>

            <select
              aria-label="Filter flags by severity"
              className="select"
              style={{ width: 'auto' }}
              value={flagSeverity}
              onChange={(e) => setFlagSeverity(e.target.value)}
            >
              <option value="">All severities</option>
              <option value="HIGH">HIGH</option>
              <option value="MEDIUM">MEDIUM</option>
              <option value="LOW">LOW</option>
            </select>

            <select
              aria-label="Sort flags"
              className="select"
              style={{ width: 'auto' }}
              value={flagSort}
              onChange={(e) => setFlagSort(e.target.value as 'createdAt,desc' | 'score,desc')}
            >
              <option value="createdAt,desc">Newest first</option>
              <option value="score,desc">Highest score</option>
            </select>
          </div>

          {flagsQuery.isLoading && <LoadingState message="Loading flags..." />}
          {flagsQuery.isError && (
            <ErrorState
              message={flagsQuery.error instanceof Error ? flagsQuery.error.message : 'Failed to load flags.'}
              onRetry={() => void flagsQuery.refetch()}
            />
          )}
          {flagsQuery.data && flagsQuery.data.items.length === 0 && (
            <EmptyState
              title="No matching flags"
              description="No advisory review cues match the active filters."
            />
          )}

          {flagsQuery.data?.items.map((flag) => {
            const isNew = newFlagIds.has(flag.id);
            return (
              <article
                key={flag.id}
                className={`flag-item${isNew ? ' flag-new' : ''}`}
                data-testid={`flag-card-${flag.id}`}
              >
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '0.5rem', flexWrap: 'wrap', marginBottom: '0.4rem' }}>
                  <div style={{ display: 'flex', alignItems: 'center', gap: '0.45rem', flexWrap: 'wrap' }}>
                    <SeverityBadge severity={flag.severity} />
                    <FlagStatusBadge status={flag.status} />
                    <span className="pill">{flag.ruleId}</span>
                    <span style={{ fontSize: '0.82rem', fontWeight: 700 }}>{flag.score} pts</span>
                  </div>
                  <span style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>
                    {new Date(flag.createdAt).toLocaleTimeString()}
                  </span>
                </div>

                <h3 style={{ margin: '0.25rem 0', fontSize: '0.98rem' }}>{flag.title}</h3>
                <p style={{ margin: '0 0 0.6rem', fontSize: '0.86rem', color: 'var(--text-muted)' }}>
                  {flag.summary}
                </p>

                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '0.5rem', flexWrap: 'wrap', fontSize: '0.82rem' }}>
                  <span>
                    Candidate: <strong>{flag.candidate.displayName}</strong> · Signals: {flag.signalCount}
                  </span>
                  <div style={{ display: 'flex', gap: '0.5rem' }}>
                    <Link to={`/proctor/sessions/${flag.sessionId}`} className="btn btn-sm">
                      Timeline
                    </Link>
                    <Link to={`/proctor/flags/${flag.id}`} className="btn btn-sm btn-primary">
                      <span>Inspect Evidence</span>
                      <ExternalLink size={13} aria-hidden="true" />
                    </Link>
                  </div>
                </div>
              </article>
            );
          })}
        </section>

        {/* Right: Sessions Table */}
        <section className="card" aria-label="Exam Sessions">
          <h2 style={{ margin: '0 0 0.75rem', fontSize: '1.05rem' }}>Sessions</h2>

          <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap', marginBottom: '0.9rem' }}>
            <input
              type="search"
              aria-label="Search candidate"
              placeholder="Search candidate..."
              className="input"
              style={{ flex: 1, minWidth: 140 }}
              value={sessionSearch}
              onChange={(e) => setSessionSearch(e.target.value)}
            />
            <select
              aria-label="Filter sessions by status"
              className="select"
              style={{ width: 'auto' }}
              value={sessionStatus}
              onChange={(e) => setSessionStatus(e.target.value)}
            >
              <option value="">All statuses</option>
              <option value="ACTIVE">ACTIVE</option>
              <option value="CREATED">CREATED</option>
              <option value="ENDED">ENDED</option>
              <option value="ABANDONED">ABANDONED</option>
            </select>
            <select
              aria-label="Sort sessions"
              className="select"
              style={{ width: 'auto' }}
              value={sessionSort}
              onChange={(e) => setSessionSort(e.target.value as 'risk,desc' | 'startedAt,desc')}
            >
              <option value="risk,desc">Highest risk</option>
              <option value="startedAt,desc">Latest started</option>
            </select>
          </div>

          {sessionsQuery.isLoading && <LoadingState message="Loading sessions..." />}
          {sessionsQuery.isError && (
            <ErrorState
              message={sessionsQuery.error instanceof Error ? sessionsQuery.error.message : 'Failed to load sessions.'}
              onRetry={() => void sessionsQuery.refetch()}
            />
          )}
          {sessionsQuery.data && sessionsQuery.data.items.length === 0 && (
            <EmptyState title="No sessions" description="No sessions match your filters." />
          )}

          {sessionsQuery.data && sessionsQuery.data.items.length > 0 && (
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    <th>Candidate</th>
                    <th>Status</th>
                    <th>Risk Cue</th>
                    <th>Flags</th>
                    <th>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {sessionsQuery.data.items.map((session) => {
                    const risk = session.riskScore ?? 0;
                    const riskColor =
                      risk >= 50 ? '#b91c1c' : risk >= 25 ? '#b45309' : risk > 0 ? '#1d4ed8' : '#6b7280';
                    return (
                      <tr key={session.id}>
                        <td>
                          <div style={{ fontWeight: 600 }}>{session.candidate.displayName}</div>
                          <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>
                            {session.candidate.username}
                          </div>
                        </td>
                        <td>
                          <SessionStatusBadge status={session.status} />
                        </td>
                        <td>
                          <div style={{ display: 'flex', alignItems: 'center', gap: '0.45rem' }}>
                            <div className="risk-bar-track" aria-label={`Risk score ${risk}`}>
                              <div
                                className="risk-bar-fill"
                                style={{ width: `${risk}%`, background: riskColor }}
                              />
                            </div>
                            <span style={{ fontSize: '0.8rem', fontWeight: 700 }}>{risk}</span>
                          </div>
                        </td>
                        <td>
                          <div style={{ display: 'flex', alignItems: 'center', gap: '0.35rem' }}>
                            <span>{session.flagCount ?? 0}</span>
                            <SeverityBadge severity={session.maxSeverity} />
                          </div>
                        </td>
                        <td>
                          <div style={{ display: 'flex', gap: '0.35rem', flexWrap: 'wrap' }}>
                            <button
                              type="button"
                              className="btn btn-sm"
                              onClick={() => setSelectedSessionId(session.id)}
                            >
                              Filter
                            </button>
                            <Link to={`/proctor/sessions/${session.id}`} className="btn btn-sm">
                              Timeline
                            </Link>
                          </div>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
