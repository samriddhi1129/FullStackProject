import { useEffect, useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, CheckCircle2, Trash2, UserPlus } from 'lucide-react';
import { apiClient, ApiClientError } from '../../api/client';
import type {
  AdminExamOverviewDto,
  AssignmentDto,
  AssignmentRole,
  AuditLogItemDto,
  AuthUserDto,
  BulkAssignmentResponse,
  CreateOrUpdateExamRequest,
  ExamDto,
  ExamStatus,
  PagedResponse,
} from '../../api/types';
import { EmptyState, ErrorState, LoadingState } from '../../components/FeedbackStates';
import { ExamStatusBadge } from '../../components/StatusBadge';

type TabKey = 'details' | 'assignments' | 'overview' | 'audit';

function MetricBarRow({
  label,
  count,
  max,
  color,
}: {
  label: string;
  count: number;
  max: number;
  color: string;
}) {
  const pct = max > 0 ? Math.round((count / max) * 100) : 0;
  return (
    <div style={{ marginBottom: '0.65rem' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.84rem', marginBottom: '0.2rem' }}>
        <span>{label}</span>
        <strong>{count}</strong>
      </div>
      <div style={{ height: 10, borderRadius: 999, background: 'var(--surface-muted)', overflow: 'hidden' }}>
        <div style={{ width: `${pct}%`, height: '100%', background: color, borderRadius: 999 }} />
      </div>
    </div>
  );
}

export function AdminExamDetailPage() {
  const { id: examId } = useParams<{ id: string }>();
  const queryClient = useQueryClient();
  const [activeTab, setActiveTab] = useState<TabKey>('details');

  // Details state
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [durationMinutes, setDurationMinutes] = useState(60);
  const [noticeText, setNoticeText] = useState('');
  const [statusError, setStatusError] = useState<string | null>(null);
  const [detailsSuccess, setDetailsSuccess] = useState<string | null>(null);
  const [confirmTransition, setConfirmTransition] = useState<ExamStatus | null>(null);

  // Assignments state
  const [assignRole, setAssignRole] = useState<AssignmentRole>('PROCTOR');
  const [selectedUserIds, setSelectedUserIds] = useState<string[]>([]);
  const [assignMessage, setAssignMessage] = useState<string | null>(null);
  const [assignError, setAssignError] = useState<string | null>(null);

  // Audit filter
  const [auditExamOnly, setAuditExamOnly] = useState(true);

  const examQuery = useQuery({
    queryKey: ['admin-exam', examId],
    enabled: Boolean(examId),
    queryFn: () => apiClient.get<ExamDto>(`/api/exams/${examId}`),
  });

  useEffect(() => {
    if (examQuery.data) {
      setTitle(examQuery.data.title);
      setDescription(examQuery.data.description ?? '');
      setDurationMinutes(examQuery.data.durationMinutes);
      setNoticeText(examQuery.data.noticeText);
    }
  }, [examQuery.data]);

  const assignmentsQuery = useQuery({
    queryKey: ['admin-exam-assignments', examId],
    enabled: Boolean(examId) && activeTab === 'assignments',
    queryFn: () => apiClient.get<AssignmentDto[]>(`/api/exams/${examId}/assignments`),
  });

  const usersQuery = useQuery({
    queryKey: ['admin-users-for-assign', assignRole],
    enabled: activeTab === 'assignments',
    queryFn: () =>
      apiClient.get<PagedResponse<AuthUserDto>>(`/api/admin/users?role=${assignRole}&size=100`),
  });

  const overviewQuery = useQuery({
    queryKey: ['admin-exam-overview', examId],
    enabled: Boolean(examId) && activeTab === 'overview',
    queryFn: () => apiClient.get<AdminExamOverviewDto>(`/api/admin/exams/${examId}/overview`),
  });

  const auditQuery = useQuery({
    queryKey: ['admin-audit'],
    enabled: activeTab === 'audit',
    queryFn: () => apiClient.get<PagedResponse<AuditLogItemDto>>('/api/admin/audit?size=50'),
  });

  const updateExamMutation = useMutation({
    mutationFn: (body: CreateOrUpdateExamRequest) =>
      apiClient.put<ExamDto>(`/api/exams/${examId}`, body),
    onSuccess: (updated) => {
      setStatusError(null);
      setDetailsSuccess(`Exam updated (notice v${updated.noticeVersion}).`);
      void queryClient.invalidateQueries({ queryKey: ['admin-exam', examId] });
    },
    onError: (err) => {
      setDetailsSuccess(null);
      setStatusError(err instanceof ApiClientError ? err.message : 'Unable to update exam.');
    },
  });

  const statusMutation = useMutation({
    mutationFn: (status: ExamStatus) =>
      apiClient.put<ExamDto>(`/api/exams/${examId}/status`, { status }),
    onSuccess: (updated) => {
      setConfirmTransition(null);
      setStatusError(null);
      setDetailsSuccess(`Exam status updated to ${updated.status}.`);
      void queryClient.invalidateQueries({ queryKey: ['admin-exam', examId] });
    },
    onError: (err) => {
      setConfirmTransition(null);
      setStatusError(err instanceof ApiClientError ? err.message : 'Unable to change status.');
    },
  });

  const bulkAssignMutation = useMutation({
    mutationFn: (payload: { userIds: string[]; assignmentRole: AssignmentRole }) =>
      apiClient.post<BulkAssignmentResponse>(`/api/exams/${examId}/assignments/bulk`, payload),
    onSuccess: (res) => {
      setAssignError(null);
      setAssignMessage(`Assigned ${res.created} user(s) (${res.skipped} skipped).`);
      setSelectedUserIds([]);
      void queryClient.invalidateQueries({ queryKey: ['admin-exam-assignments', examId] });
    },
    onError: (err) => {
      setAssignMessage(null);
      setAssignError(err instanceof ApiClientError ? err.message : 'Unable to assign users.');
    },
  });

  const removeAssignMutation = useMutation({
    mutationFn: (assignmentId: string) =>
      apiClient.delete(`/api/exams/${examId}/assignments/${assignmentId}`),
    onSuccess: () => {
      setAssignError(null);
      void queryClient.invalidateQueries({ queryKey: ['admin-exam-assignments', examId] });
    },
    onError: (err) => {
      setAssignError(err instanceof ApiClientError ? err.message : 'Unable to remove assignment.');
    },
  });

  const handleDetailsSubmit = (e: FormEvent) => {
    e.preventDefault();
    updateExamMutation.mutate({
      title: title.trim(),
      description: description.trim() || undefined,
      durationMinutes: Number(durationMinutes),
      noticeText: noticeText.trim(),
    });
  };

  if (examQuery.isLoading) return <LoadingState message="Loading exam details..." />;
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
  const assignments = assignmentsQuery.data ?? [];
  const assignedIds = new Set(assignments.map((a) => a.user.id));
  const candidateUsers = (usersQuery.data?.items ?? []).filter((u) => !assignedIds.has(u.id));

  const auditItems = (auditQuery.data?.items ?? []).filter(
    (item) => !auditExamOnly || item.targetId === exam.id,
  );

  return (
    <div>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.75rem', marginBottom: '1rem' }}>
        <Link to="/admin/exams" className="btn btn-sm">
          <ArrowLeft size={14} aria-hidden="true" />
          <span>Back to Exams</span>
        </Link>
        {exam.status === 'ACTIVE' && (
          <Link to={`/proctor/exams/${exam.id}`} className="btn btn-sm btn-primary">
            Open Live Proctor View
          </Link>
        )}
      </div>

      <div className="page-header">
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem', flexWrap: 'wrap' }}>
            <h1 className="page-title">{exam.title}</h1>
            <ExamStatusBadge status={exam.status} />
            <span className="pill">Notice v{exam.noticeVersion}</span>
          </div>
          <p className="page-subtitle">Exam ID: {exam.id}</p>
        </div>

        <div style={{ display: 'flex', gap: '0.5rem' }}>
          {exam.status === 'DRAFT' && (
            <button
              type="button"
              className="btn btn-primary"
              onClick={() => setConfirmTransition('ACTIVE')}
            >
              Activate Exam
            </button>
          )}
          {exam.status === 'ACTIVE' && (
            <button
              type="button"
              className="btn btn-danger"
              onClick={() => setConfirmTransition('ENDED')}
            >
              End Exam
            </button>
          )}
        </div>
      </div>

      {statusError && (
        <div className="alert alert-error" role="alert">
          {statusError}
        </div>
      )}
      {detailsSuccess && (
        <div className="alert alert-success" role="status">
          <CheckCircle2 size={15} aria-hidden="true" style={{ marginRight: 6, verticalAlign: 'text-bottom' }} />
          {detailsSuccess}
        </div>
      )}

      <div className="tabs" role="tablist" aria-label="Exam administration sections">
        {(['details', 'assignments', 'overview', 'audit'] as TabKey[]).map((tab) => (
          <button
            key={tab}
            type="button"
            role="tab"
            aria-selected={activeTab === tab}
            className={`tab-btn${activeTab === tab ? ' active' : ''}`}
            onClick={() => setActiveTab(tab)}
          >
            {tab.charAt(0).toUpperCase() + tab.slice(1)}
          </button>
        ))}
      </div>

      {activeTab === 'details' && (
        <section className="card">
          <h2 style={{ marginTop: 0, fontSize: '1.05rem' }}>Exam Details</h2>
          <form onSubmit={handleDetailsSubmit}>
            <div className="field">
              <label htmlFor="detail-title">Title</label>
              <input
                id="detail-title"
                className="input"
                disabled={exam.status === 'ENDED'}
                required
                value={title}
                onChange={(e) => setTitle(e.target.value)}
              />
            </div>

            <div className="field">
              <label htmlFor="detail-desc">Description</label>
              <input
                id="detail-desc"
                className="input"
                disabled={exam.status === 'ENDED'}
                value={description}
                onChange={(e) => setDescription(e.target.value)}
              />
            </div>

            <div className="field">
              <label htmlFor="detail-duration">Duration (minutes)</label>
              <input
                id="detail-duration"
                type="number"
                min={5}
                max={480}
                className="input"
                disabled={exam.status === 'ENDED'}
                required
                value={durationMinutes}
                onChange={(e) => setDurationMinutes(Number(e.target.value))}
              />
            </div>

            <div className="field">
              <label htmlFor="detail-notice">Notice text (changing increments noticeVersion)</label>
              <textarea
                id="detail-notice"
                className="textarea"
                rows={4}
                disabled={exam.status === 'ENDED'}
                required
                value={noticeText}
                onChange={(e) => setNoticeText(e.target.value)}
              />
            </div>

            {exam.status !== 'ENDED' && (
              <button type="submit" className="btn btn-primary" disabled={updateExamMutation.isPending}>
                {updateExamMutation.isPending ? 'Saving...' : 'Save Changes'}
              </button>
            )}
          </form>
        </section>
      )}

      {activeTab === 'assignments' && (
        <div className="grid-2">
          <section className="card">
            <h2 style={{ marginTop: 0, fontSize: '1.05rem' }}>Assign Proctors & Candidates</h2>

            {assignMessage && <div className="alert alert-success">{assignMessage}</div>}
            {assignError && (
              <div className="alert alert-error" role="alert">
                {assignError}
              </div>
            )}

            <div className="field">
              <label htmlFor="assign-role-select">Assignment role</label>
              <select
                id="assign-role-select"
                className="select"
                value={assignRole}
                onChange={(e) => {
                  setAssignRole(e.target.value as AssignmentRole);
                  setSelectedUserIds([]);
                }}
              >
                <option value="PROCTOR">PROCTOR</option>
                <option value="CANDIDATE">CANDIDATE</option>
              </select>
            </div>

            {usersQuery.isLoading && <LoadingState message="Loading users..." />}
            {candidateUsers.length === 0 && !usersQuery.isLoading ? (
              <EmptyState title={`All ${assignRole.toLowerCase()}s assigned`} />
            ) : (
              <div>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.5rem' }}>
                  <span style={{ fontSize: '0.84rem', color: 'var(--text-muted)' }}>
                    Available {assignRole.toLowerCase()}s ({candidateUsers.length})
                  </span>
                  <button
                    type="button"
                    className="btn btn-sm"
                    onClick={() => setSelectedUserIds(candidateUsers.map((u) => u.id))}
                  >
                    Select all
                  </button>
                </div>

                <div style={{ maxHeight: 240, overflowY: 'auto', border: '1px solid var(--border)', borderRadius: 8, padding: '0.5rem', marginBottom: '0.85rem' }}>
                  {candidateUsers.map((u) => (
                    <label
                      key={u.id}
                      style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', padding: '0.35rem', cursor: 'pointer' }}
                    >
                      <input
                        type="checkbox"
                        checked={selectedUserIds.includes(u.id)}
                        onChange={(e) => {
                          setSelectedUserIds((prev) =>
                            e.target.checked ? [...prev, u.id] : prev.filter((id) => id !== u.id),
                          );
                        }}
                      />
                      <span>
                        <strong>{u.displayName}</strong> ({u.username})
                      </span>
                    </label>
                  ))}
                </div>

                <button
                  type="button"
                  className="btn btn-primary"
                  disabled={selectedUserIds.length === 0 || exam.status === 'ENDED' || bulkAssignMutation.isPending}
                  onClick={() =>
                    bulkAssignMutation.mutate({
                      userIds: selectedUserIds,
                      assignmentRole: assignRole,
                    })
                  }
                >
                  <UserPlus size={15} aria-hidden="true" />
                  <span>Assign Selected ({selectedUserIds.length})</span>
                </button>
              </div>
            )}
          </section>

          <section className="card">
            <h2 style={{ marginTop: 0, fontSize: '1.05rem' }}>
              Current Assignments ({assignments.length})
            </h2>
            {assignmentsQuery.isLoading && <LoadingState message="Loading assignments..." />}
            {assignments.length === 0 && !assignmentsQuery.isLoading ? (
              <EmptyState title="No assignments yet" description="Assign at least 1 proctor and 1 candidate to activate." />
            ) : (
              <div className="table-wrap">
                <table className="table">
                  <thead>
                    <tr>
                      <th>User</th>
                      <th>Role</th>
                      <th>Action</th>
                    </tr>
                  </thead>
                  <tbody>
                    {assignments.map((a) => (
                      <tr key={a.id}>
                        <td>
                          <strong>{a.user.displayName}</strong>{' '}
                          <span style={{ color: 'var(--text-muted)' }}>({a.user.username})</span>
                        </td>
                        <td>
                          <span className="pill">{a.assignmentRole}</span>
                        </td>
                        <td>
                          <button
                            type="button"
                            className="btn btn-sm"
                            aria-label={`Remove ${a.user.username}`}
                            disabled={exam.status === 'ENDED' || removeAssignMutation.isPending}
                            onClick={() => removeAssignMutation.mutate(a.id)}
                          >
                            <Trash2 size={13} aria-hidden="true" />
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </div>
      )}

      {activeTab === 'overview' && (
        <div>
          {overviewQuery.isLoading && <LoadingState message="Loading exam overview..." />}
          {overviewQuery.isError && (
            <ErrorState
              message={overviewQuery.error instanceof Error ? overviewQuery.error.message : 'Unable to load overview.'}
              onRetry={() => void overviewQuery.refetch()}
            />
          )}
          {overviewQuery.data && (
            <>
              <div className="grid-4" style={{ marginBottom: '1rem' }}>
                <div className="card">
                  <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>Proctors Assigned</div>
                  <div style={{ fontSize: '1.5rem', fontWeight: 700 }}>{overviewQuery.data.proctorCount}</div>
                </div>
                <div className="card">
                  <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>Candidates Assigned</div>
                  <div style={{ fontSize: '1.5rem', fontWeight: 700 }}>{overviewQuery.data.candidateCount}</div>
                </div>
                <div className="card">
                  <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>Total Sessions</div>
                  <div style={{ fontSize: '1.5rem', fontWeight: 700 }}>{overviewQuery.data.sessionCount}</div>
                </div>
                <div className="card">
                  <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>Active Sessions</div>
                  <div style={{ fontSize: '1.5rem', fontWeight: 700 }}>{overviewQuery.data.activeSessionCount}</div>
                </div>
              </div>

              <div className="grid-2">
                <div className="card">
                  <h2 style={{ marginTop: 0, fontSize: '1rem' }}>Flags by Review Status</h2>
                  {(() => {
                    const fc = overviewQuery.data.flagCounts;
                    const max = Math.max(1, fc.OPEN, fc.IN_REVIEW, fc.CONFIRMED, fc.DISMISSED);
                    return (
                      <>
                        <MetricBarRow label="OPEN" count={fc.OPEN} max={max} color="#b91c1c" />
                        <MetricBarRow label="IN REVIEW" count={fc.IN_REVIEW} max={max} color="#b45309" />
                        <MetricBarRow label="CONFIRMED" count={fc.CONFIRMED} max={max} color="#1d4ed8" />
                        <MetricBarRow label="DISMISSED" count={fc.DISMISSED} max={max} color="#15803d" />
                      </>
                    );
                  })()}
                </div>

                <div className="card">
                  <h2 style={{ marginTop: 0, fontSize: '1rem' }}>Flags by Severity</h2>
                  {(() => {
                    const sc = overviewQuery.data.severityCounts;
                    const max = Math.max(1, sc.LOW, sc.MEDIUM, sc.HIGH);
                    return (
                      <>
                        <MetricBarRow label="HIGH" count={sc.HIGH} max={max} color="#b91c1c" />
                        <MetricBarRow label="MEDIUM" count={sc.MEDIUM} max={max} color="#b45309" />
                        <MetricBarRow label="LOW" count={sc.LOW} max={max} color="#1d4ed8" />
                      </>
                    );
                  })()}
                </div>
              </div>
            </>
          )}
        </div>
      )}

      {activeTab === 'audit' && (
        <section className="card">
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.85rem' }}>
            <h2 style={{ margin: 0, fontSize: '1.05rem' }}>Audit Log</h2>
            <label style={{ display: 'flex', alignItems: 'center', gap: '0.4rem', fontSize: '0.85rem', cursor: 'pointer' }}>
              <input
                type="checkbox"
                checked={auditExamOnly}
                onChange={(e) => setAuditExamOnly(e.target.checked)}
              />
              <span>This exam only</span>
            </label>
          </div>

          {auditQuery.isLoading && <LoadingState message="Loading audit log..." />}
          {auditItems.length === 0 && !auditQuery.isLoading ? (
            <EmptyState title="No audit entries" />
          ) : (
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    <th>Time</th>
                    <th>Actor</th>
                    <th>Action</th>
                    <th>Detail</th>
                  </tr>
                </thead>
                <tbody>
                  {auditItems.map((entry, idx) => (
                    <tr key={`${entry.at}-${idx}`}>
                      <td style={{ fontSize: '0.82rem' }}>{new Date(entry.at).toLocaleString()}</td>
                      <td>{entry.actor}</td>
                      <td>
                        <span className="pill">{entry.action}</span>
                      </td>
                      <td>{entry.detail}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}

      {confirmTransition && (
        <div className="modal-backdrop" role="dialog" aria-modal="true" aria-label="Confirm exam status change">
          <div className="modal-panel" style={{ maxWidth: 440 }}>
            <h2 style={{ marginTop: 0 }}>Confirm Status Change</h2>
            <p>
              Transition <strong>{exam.title}</strong> from <strong>{exam.status}</strong> to{' '}
              <strong>{confirmTransition}</strong>?
            </p>
            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '0.6rem' }}>
              <button type="button" className="btn" onClick={() => setConfirmTransition(null)}>
                Cancel
              </button>
              <button
                type="button"
                className="btn btn-primary"
                disabled={statusMutation.isPending}
                onClick={() => statusMutation.mutate(confirmTransition)}
              >
                {statusMutation.isPending ? 'Updating...' : `Confirm ${confirmTransition}`}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
