import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useMutation, useQuery } from '@tanstack/react-query';
import { Clock, PlayCircle } from 'lucide-react';
import { apiClient, ApiClientError } from '../../api/client';
import type { ExamDto, PagedResponse, StartSessionResponse } from '../../api/types';
import { EmptyState, ErrorState, LoadingState } from '../../components/FeedbackStates';
import { ExamStatusBadge } from '../../components/StatusBadge';

export function CandidateExamsPage() {
  const navigate = useNavigate();
  const [actionError, setActionError] = useState<string | null>(null);

  const examsQuery = useQuery({
    queryKey: ['candidate-exams'],
    queryFn: () => apiClient.get<PagedResponse<ExamDto>>('/api/exams?status=ACTIVE&size=50'),
  });

  const startMutation = useMutation({
    mutationFn: (examId: string) =>
      apiClient.post<StartSessionResponse>(`/api/exams/${examId}/sessions`),
    onSuccess: (res) => {
      if (res.requiresAck) {
        navigate(`/candidate/session/${res.sessionId}/notice`, {
          state: {
            noticeVersion: res.noticeVersion,
            noticeText: res.noticeText,
          },
        });
      } else {
        navigate(`/candidate/session/${res.sessionId}/exam`);
      }
    },
    onError: (err) => {
      setActionError(err instanceof ApiClientError ? err.message : 'Unable to start exam session.');
    },
  });

  return (
    <div>
      <div className="page-header">
        <div>
          <h1 className="page-title">My Assigned Exams</h1>
          <p className="page-subtitle">
            Select an active exam to review the monitoring notice and begin your session.
          </p>
        </div>
      </div>

      {actionError && (
        <div className="alert alert-error" role="alert">
          {actionError}
        </div>
      )}

      {examsQuery.isLoading && <LoadingState message="Loading assigned exams..." />}
      {examsQuery.isError && (
        <ErrorState
          message={examsQuery.error instanceof Error ? examsQuery.error.message : 'Failed to load exams.'}
          onRetry={() => void examsQuery.refetch()}
        />
      )}

      {examsQuery.data && examsQuery.data.items.length === 0 && (
        <EmptyState
          title="No active exams assigned"
          description="You do not currently have any active exams assigned to your account."
        />
      )}

      {examsQuery.data && examsQuery.data.items.length > 0 && (
        <div className="grid-2">
          {examsQuery.data.items.map((exam) => (
            <article key={exam.id} className="card">
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '0.75rem' }}>
                <h2 style={{ margin: 0, fontSize: '1.1rem' }}>{exam.title}</h2>
                <ExamStatusBadge status={exam.status} />
              </div>

              {exam.description && (
                <p style={{ color: 'var(--text-muted)', fontSize: '0.9rem', margin: '0.5rem 0 0.9rem' }}>
                  {exam.description}
                </p>
              )}

              <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', fontSize: '0.85rem', color: 'var(--text-muted)', marginBottom: '1rem' }}>
                <Clock size={15} aria-hidden="true" />
                <span>Duration: {exam.durationMinutes} minutes</span>
              </div>

              <button
                type="button"
                className="btn btn-primary"
                disabled={exam.status !== 'ACTIVE' || startMutation.isPending}
                onClick={() => {
                  setActionError(null);
                  startMutation.mutate(exam.id);
                }}
              >
                <PlayCircle size={16} aria-hidden="true" />
                <span>{startMutation.isPending ? 'Starting...' : 'Start Exam'}</span>
              </button>
            </article>
          ))}
        </div>
      )}
    </div>
  );
}
