import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Plus, Trash2 } from 'lucide-react';
import { apiClient, ApiClientError } from '../../api/client';
import type { CreateOrUpdateExamRequest, ExamDto, PagedResponse } from '../../api/types';
import { EmptyState, ErrorState, LoadingState } from '../../components/FeedbackStates';
import { ExamStatusBadge } from '../../components/StatusBadge';

const DEFAULT_NOTICE =
  'During this exam, only first-party page-integrity signals (visibility changes, focus changes, and unexpected DOM changes inside the exam page) are recorded as advisory review cues.';

export function AdminExamsPage() {
  const queryClient = useQueryClient();
  const [statusFilter, setStatusFilter] = useState('');
  const [showCreate, setShowCreate] = useState(false);

  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [durationMinutes, setDurationMinutes] = useState(60);
  const [startsAt, setStartsAt] = useState('');
  const [endsAt, setEndsAt] = useState('');
  const [noticeText, setNoticeText] = useState(DEFAULT_NOTICE);
  const [formError, setFormError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [actionError, setActionError] = useState<string | null>(null);

  const examsQuery = useQuery({
    queryKey: ['admin-exams', statusFilter],
    queryFn: () => {
      const qs = new URLSearchParams({ size: '50' });
      if (statusFilter) qs.set('status', statusFilter);
      return apiClient.get<PagedResponse<ExamDto>>(`/api/exams?${qs.toString()}`);
    },
  });

  const createMutation = useMutation({
    mutationFn: (body: CreateOrUpdateExamRequest) => apiClient.post<ExamDto>('/api/exams', body),
    onSuccess: () => {
      setShowCreate(false);
      setTitle('');
      setDescription('');
      setDurationMinutes(60);
      setStartsAt('');
      setEndsAt('');
      setNoticeText(DEFAULT_NOTICE);
      setFormError(null);
      setFieldErrors({});
      void queryClient.invalidateQueries({ queryKey: ['admin-exams'] });
    },
    onError: (err) => {
      if (err instanceof ApiClientError) {
        setFormError(err.message);
        const mapped: Record<string, string> = {};
        for (const d of err.details) mapped[d.field] = d.issue;
        setFieldErrors(mapped);
      } else {
        setFormError('Failed to create exam.');
      }
    },
  });

  const deleteMutation = useMutation({
    mutationFn: (examId: string) => apiClient.delete(`/api/exams/${examId}`),
    onSuccess: () => {
      setActionError(null);
      void queryClient.invalidateQueries({ queryKey: ['admin-exams'] });
    },
    onError: (err) => {
      setActionError(err instanceof ApiClientError ? err.message : 'Unable to delete exam.');
    },
  });

  const handleCreateSubmit = (e: FormEvent) => {
    e.preventDefault();
    setFormError(null);
    setFieldErrors({});
    createMutation.mutate({
      title: title.trim(),
      description: description.trim() || undefined,
      durationMinutes: Number(durationMinutes),
      startsAt: startsAt ? new Date(startsAt).toISOString() : null,
      endsAt: endsAt ? new Date(endsAt).toISOString() : null,
      noticeText: noticeText.trim(),
    });
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1 className="page-title">Exam Administration</h1>
          <p className="page-subtitle">Create exams, manage monitoring notices, assign participants, and inspect audit trails.</p>
        </div>

        <button type="button" className="btn btn-primary" onClick={() => setShowCreate(true)}>
          <Plus size={16} aria-hidden="true" />
          <span>New exam</span>
        </button>
      </div>

      {actionError && (
        <div className="alert alert-error" role="alert">
          {actionError}
        </div>
      )}

      <div style={{ display: 'flex', gap: '0.75rem', alignItems: 'center', marginBottom: '1rem' }}>
        <label htmlFor="admin-exam-status-filter" style={{ fontSize: '0.875rem', fontWeight: 600 }}>
          Filter status:
        </label>
        <select
          id="admin-exam-status-filter"
          className="select"
          style={{ width: 'auto' }}
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
        >
          <option value="">All statuses</option>
          <option value="DRAFT">DRAFT</option>
          <option value="ACTIVE">ACTIVE</option>
          <option value="ENDED">ENDED</option>
        </select>
      </div>

      {examsQuery.isLoading && <LoadingState message="Loading exams..." />}
      {examsQuery.isError && (
        <ErrorState
          message={examsQuery.error instanceof Error ? examsQuery.error.message : 'Failed to load exams.'}
          onRetry={() => void examsQuery.refetch()}
        />
      )}

      {examsQuery.data && examsQuery.data.items.length === 0 && (
        <EmptyState
          title="No exams found"
          description="Create your first exam to configure monitoring and assign proctors and candidates."
          action={
            <button type="button" className="btn btn-primary" onClick={() => setShowCreate(true)}>
              New exam
            </button>
          }
        />
      )}

      {examsQuery.data && examsQuery.data.items.length > 0 && (
        <div className="card">
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th>Title</th>
                  <th>Status</th>
                  <th>Window</th>
                  <th>Duration</th>
                  <th>Notice</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {examsQuery.data.items.map((exam) => (
                  <tr key={exam.id}>
                    <td>
                      <Link to={`/admin/exams/${exam.id}`} style={{ fontWeight: 600 }}>
                        {exam.title}
                      </Link>
                      {exam.description && (
                        <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>
                          {exam.description}
                        </div>
                      )}
                    </td>
                    <td>
                      <ExamStatusBadge status={exam.status} />
                    </td>
                    <td style={{ fontSize: '0.82rem' }}>
                      {exam.startsAt ? new Date(exam.startsAt).toLocaleString() : 'Flexible'}
                      {exam.endsAt ? ` – ${new Date(exam.endsAt).toLocaleString()}` : ''}
                    </td>
                    <td>{exam.durationMinutes} min</td>
                    <td>v{exam.noticeVersion}</td>
                    <td>
                      <div style={{ display: 'flex', gap: '0.45rem' }}>
                        <Link to={`/admin/exams/${exam.id}`} className="btn btn-sm">
                          Manage
                        </Link>
                        {exam.status === 'DRAFT' && (
                          <button
                            type="button"
                            className="btn btn-sm"
                            aria-label={`Delete ${exam.title}`}
                            onClick={() => deleteMutation.mutate(exam.id)}
                          >
                            <Trash2 size={13} aria-hidden="true" />
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {showCreate && (
        <div className="modal-backdrop" role="dialog" aria-modal="true" aria-label="Create new exam">
          <div className="modal-panel">
            <h2 style={{ marginTop: 0 }}>Create New Exam</h2>
            {formError && (
              <div className="alert alert-error" role="alert">
                {formError}
              </div>
            )}
            <form onSubmit={handleCreateSubmit}>
              <div className="field">
                <label htmlFor="exam-title">Title</label>
                <input
                  id="exam-title"
                  className="input"
                  required
                  maxLength={120}
                  value={title}
                  onChange={(e) => setTitle(e.target.value)}
                />
                {fieldErrors.title && <span className="field-error">{fieldErrors.title}</span>}
              </div>

              <div className="field">
                <label htmlFor="exam-desc">Description</label>
                <input
                  id="exam-desc"
                  className="input"
                  value={description}
                  onChange={(e) => setDescription(e.target.value)}
                />
              </div>

              <div className="grid-3">
                <div className="field">
                  <label htmlFor="exam-duration">Duration (min)</label>
                  <input
                    id="exam-duration"
                    type="number"
                    min={5}
                    max={480}
                    className="input"
                    required
                    value={durationMinutes}
                    onChange={(e) => setDurationMinutes(Number(e.target.value))}
                  />
                  {fieldErrors.durationMinutes && (
                    <span className="field-error">{fieldErrors.durationMinutes}</span>
                  )}
                </div>

                <div className="field">
                  <label htmlFor="exam-starts">Starts at</label>
                  <input
                    id="exam-starts"
                    type="datetime-local"
                    className="input"
                    value={startsAt}
                    onChange={(e) => setStartsAt(e.target.value)}
                  />
                </div>

                <div className="field">
                  <label htmlFor="exam-ends">Ends at</label>
                  <input
                    id="exam-ends"
                    type="datetime-local"
                    className="input"
                    value={endsAt}
                    onChange={(e) => setEndsAt(e.target.value)}
                  />
                </div>
              </div>

              <div className="field">
                <label htmlFor="exam-notice">Monitoring notice text (min 20 chars)</label>
                <textarea
                  id="exam-notice"
                  className="textarea"
                  rows={3}
                  required
                  value={noticeText}
                  onChange={(e) => setNoticeText(e.target.value)}
                />
                {fieldErrors.noticeText && <span className="field-error">{fieldErrors.noticeText}</span>}
              </div>

              <div
                style={{
                  background: 'var(--surface-muted)',
                  border: '1px solid var(--border)',
                  borderRadius: 8,
                  padding: '0.75rem',
                  marginBottom: '1rem',
                }}
              >
                <div style={{ fontSize: '0.74rem', fontWeight: 700, color: 'var(--text-muted)', marginBottom: '0.25rem' }}>
                  LIVE NOTICE PREVIEW
                </div>
                <div style={{ fontSize: '0.86rem', whiteSpace: 'pre-wrap' }}>
                  {noticeText || 'Notice preview appears here...'}
                </div>
              </div>

              <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '0.6rem' }}>
                <button type="button" className="btn" onClick={() => setShowCreate(false)}>
                  Cancel
                </button>
                <button type="submit" className="btn btn-primary" disabled={createMutation.isPending}>
                  {createMutation.isPending ? 'Creating...' : 'Create Exam'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
