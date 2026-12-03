import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { AlertTriangle, ArrowRight, Users } from 'lucide-react';
import { apiClient } from '../../api/client';
import type { ProctorExamOverviewDto } from '../../api/types';
import { EmptyState, ErrorState, LoadingState } from '../../components/FeedbackStates';
import { ExamStatusBadge } from '../../components/StatusBadge';

export function ProctorExamsPage() {
  const examsQuery = useQuery({
    queryKey: ['proctor-exams'],
    queryFn: () => apiClient.get<ProctorExamOverviewDto[]>('/api/proctor/exams'),
  });

  return (
    <div>
      <div className="page-header">
        <div>
          <h1 className="page-title">Assigned Exams for Proctoring</h1>
          <p className="page-subtitle">
            Monitor live sessions and inspect advisory review cues. Flags are review cues — never automatic proof.
          </p>
        </div>
      </div>

      {examsQuery.isLoading && <LoadingState message="Loading assigned proctor exams..." />}
      {examsQuery.isError && (
        <ErrorState
          message={examsQuery.error instanceof Error ? examsQuery.error.message : 'Failed to load exams.'}
          onRetry={() => void examsQuery.refetch()}
        />
      )}

      {examsQuery.data && examsQuery.data.length === 0 && (
        <EmptyState
          title="No assigned exams"
          description="You are not currently assigned as a proctor for any exam."
        />
      )}

      {examsQuery.data && examsQuery.data.length > 0 && (
        <div className="grid-2">
          {examsQuery.data.map((row) => (
            <article key={row.exam.id} className="card">
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '0.75rem' }}>
                <h2 style={{ margin: 0, fontSize: '1.1rem' }}>{row.exam.title}</h2>
                <ExamStatusBadge status={row.exam.status} />
              </div>

              {row.exam.description && (
                <p style={{ color: 'var(--text-muted)', fontSize: '0.9rem', margin: '0.5rem 0 0.9rem' }}>
                  {row.exam.description}
                </p>
              )}

              <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.5rem', marginBottom: '1rem' }}>
                <span className="pill">
                  <Users size={13} aria-hidden="true" />
                  <span>{row.activeSessionCount} active / {row.sessionCount} sessions</span>
                </span>
                <span className={row.openFlagCount > 0 ? 'pill pill-amber' : 'pill'}>
                  <AlertTriangle size={13} aria-hidden="true" />
                  <span>{row.openFlagCount} open flags</span>
                </span>
                {row.highOpenFlagCount > 0 && (
                  <span className="pill pill-red">
                    <span>{row.highOpenFlagCount} HIGH open</span>
                  </span>
                )}
              </div>

              <Link to={`/proctor/exams/${row.exam.id}`} className="btn btn-primary">
                <span>Open Live Dashboard</span>
                <ArrowRight size={15} aria-hidden="true" />
              </Link>
            </article>
          ))}
        </div>
      )}
    </div>
  );
}
