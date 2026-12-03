import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { ArrowLeft, ZoomIn, ZoomOut } from 'lucide-react';
import { apiClient } from '../../api/client';
import type { SessionSummaryDto, TimelineItemDto } from '../../api/types';
import { EmptyState, ErrorState, LoadingState } from '../../components/FeedbackStates';
import { AdvisoryCueLabel, SeverityBadge } from '../../components/SeverityBadge';
import { SessionStatusBadge } from '../../components/StatusBadge';

export function SessionTimelinePage() {
  const { id: sessionId } = useParams<{ id: string }>();
  const [includeBenign, setIncludeBenign] = useState(false);
  const [zoomLevel, setZoomLevel] = useState<1 | 2>(1);

  const sessionQuery = useQuery({
    queryKey: ['proctor-session', sessionId],
    enabled: Boolean(sessionId),
    queryFn: () => apiClient.get<SessionSummaryDto>(`/api/proctor/sessions/${sessionId}`),
  });

  const timelineQuery = useQuery({
    queryKey: ['session-timeline', sessionId, includeBenign],
    enabled: Boolean(sessionId),
    queryFn: () =>
      apiClient.get<TimelineItemDto[]>(
        `/api/sessions/${sessionId}/timeline?includeBenign=${includeBenign}`,
      ),
  });

  if (sessionQuery.isLoading || timelineQuery.isLoading) {
    return <LoadingState message="Loading session timeline..." />;
  }
  if (sessionQuery.isError) {
    return (
      <ErrorState
        message={sessionQuery.error instanceof Error ? sessionQuery.error.message : 'Unable to load session.'}
        onRetry={() => void sessionQuery.refetch()}
      />
    );
  }
  if (timelineQuery.isError) {
    return (
      <ErrorState
        message={timelineQuery.error instanceof Error ? timelineQuery.error.message : 'Unable to load timeline.'}
        onRetry={() => void timelineQuery.refetch()}
      />
    );
  }

  const session = sessionQuery.data;
  const items = timelineQuery.data ?? [];

  return (
    <div>
      {session && (
        <div style={{ marginBottom: '1rem' }}>
          <Link to={`/proctor/exams/${session.examId}`} className="btn btn-sm">
            <ArrowLeft size={14} aria-hidden="true" />
            <span>Back to Exam Dashboard</span>
          </Link>
        </div>
      )}

      <div className="card" style={{ marginBottom: '1rem' }}>
        <div style={{ display: 'flex', flexWrap: 'wrap', justifyContent: 'space-between', alignItems: 'center', gap: '0.75rem' }}>
          <div>
            <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', flexWrap: 'wrap' }}>
              <h1 className="page-title">
                Session Timeline {session ? `— ${session.candidate.displayName}` : ''}
              </h1>
              {session && <SessionStatusBadge status={session.status} />}
              <AdvisoryCueLabel />
            </div>
            {session && (
              <p className="page-subtitle">
                Risk cue score: <strong>{session.riskScore ?? 0}</strong> · Signals: {session.signalCount} · Flags:{' '}
                {session.flagCount ?? 0}
              </p>
            )}
          </div>

          <div style={{ display: 'flex', alignItems: 'center', gap: '0.75rem', flexWrap: 'wrap' }}>
            <label style={{ display: 'flex', alignItems: 'center', gap: '0.4rem', fontSize: '0.88rem', cursor: 'pointer' }}>
              <input
                type="checkbox"
                checked={includeBenign}
                onChange={(e) => setIncludeBenign(e.target.checked)}
              />
              <span>Include benign signals</span>
            </label>

            <button
              type="button"
              className="btn btn-sm"
              onClick={() => setZoomLevel((z) => (z === 1 ? 2 : 1))}
            >
              {zoomLevel === 1 ? <ZoomIn size={14} aria-hidden="true" /> : <ZoomOut size={14} aria-hidden="true" />}
              <span>{zoomLevel === 1 ? 'Expand details' : 'Compact view'}</span>
            </button>
          </div>
        </div>
      </div>

      {items.length === 0 ? (
        <EmptyState
          title="No timeline events"
          description="Try enabling 'Include benign signals' to see zero-score events."
        />
      ) : (
        <ol
          style={{
            margin: 0,
            padding: 0,
            listStyle: 'none',
            display: 'flex',
            flexDirection: 'column',
            gap: zoomLevel === 2 ? '0.9rem' : '0.55rem',
          }}
        >
          {items.map((item, idx) => {
            const flagId =
              item.kind === 'FLAG_CREATED' || item.kind === 'FLAG_UPDATED'
                ? item.ref
                : typeof item.payload?.flagId === 'string'
                  ? item.payload.flagId
                  : null;

            return (
              <li
                key={`${item.kind}-${item.ref}-${idx}`}
                className="card"
                style={{ padding: zoomLevel === 2 ? '1rem 1.2rem' : '0.75rem 1rem' }}
              >
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.5rem' }}>
                  <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', flexWrap: 'wrap' }}>
                    <span className="pill">{item.kind}</span>
                    {item.severity && <SeverityBadge severity={item.severity} />}
                    <strong>{item.label}</strong>
                  </div>

                  <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem' }}>
                    <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>
                      {new Date(item.at).toLocaleString()}
                    </span>
                    {flagId && (
                      <Link to={`/proctor/flags/${flagId}`} className="btn btn-sm btn-primary">
                        Inspect Flag
                      </Link>
                    )}
                  </div>
                </div>

                {zoomLevel === 2 && Object.keys(item.payload ?? {}).length > 0 && (
                  <pre
                    style={{
                      margin: '0.6rem 0 0',
                      padding: '0.6rem',
                      background: 'var(--surface-muted)',
                      borderRadius: 6,
                      fontSize: '0.78rem',
                      overflowX: 'auto',
                    }}
                  >
                    {JSON.stringify(item.payload, null, 2)}
                  </pre>
                )}
              </li>
            );
          })}
        </ol>
      )}
    </div>
  );
}
