import { useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, Clock, MessageSquarePlus } from 'lucide-react';
import { apiClient, ApiClientError } from '../../api/client';
import type {
  FlagDetailResponse,
  FlagReviewRequest,
  FlagReviewResponse,
  ReviewDto,
  SignalDto,
} from '../../api/types';
import { ErrorState, LoadingState } from '../../components/FeedbackStates';
import { AdvisoryCueLabel, SeverityBadge } from '../../components/SeverityBadge';
import { FlagStatusBadge } from '../../components/StatusBadge';

function ViewportThumbnail({ payload }: { payload: Record<string, unknown> }) {
  const rect = payload.rect as { x?: number; y?: number; w?: number; h?: number } | undefined;
  const coveragePct = typeof payload.coveragePct === 'number' ? payload.coveragePct : null;

  if (!rect && coveragePct === null) return null;

  const vw = 1280;
  const vh = 720;
  const xPct = Math.max(0, Math.min(100, ((rect?.x ?? 0) / vw) * 100));
  const yPct = Math.max(0, Math.min(100, ((rect?.y ?? 0) / vh) * 100));
  const wPct = rect?.w ? Math.max(4, Math.min(100 - xPct, (rect.w / vw) * 100)) : Math.min(100, Math.sqrt(coveragePct ?? 25) * 10);
  const hPct = rect?.h ? Math.max(4, Math.min(100 - yPct, (rect.h / vh) * 100)) : Math.min(100, Math.sqrt(coveragePct ?? 25) * 10);

  return (
    <div style={{ marginTop: '0.6rem' }}>
      <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)', marginBottom: '0.25rem' }}>
        Viewport placement preview ({coveragePct !== null ? `${coveragePct}% coverage` : 'estimated'})
      </div>
      <div
        aria-label="Viewport element footprint preview"
        style={{
          position: 'relative',
          width: 240,
          height: 135,
          border: '1px solid var(--border)',
          borderRadius: 6,
          background: '#f8fafc',
          overflow: 'hidden',
        }}
      >
        <div
          style={{
            position: 'absolute',
            left: `${xPct}%`,
            top: `${yPct}%`,
            width: `${wPct}%`,
            height: `${hPct}%`,
            background: 'rgba(185, 28, 28, 0.25)',
            border: '2px solid #b91c1c',
            borderRadius: 3,
          }}
        />
      </div>
    </div>
  );
}

function SignalEvidenceCard({ signal }: { signal: SignalDto }) {
  const p = signal.payload ?? {};
  const rawFields: Array<[string, unknown]> = [
    ['Selector', p.selector],
    ['Tag', p.tag],
    ['Position', p.position],
    ['zIndex', p.zIndex],
    ['Opacity', p.opacity],
    ['Pointer events', p.pointerEvents],
    ['Coverage %', p.coveragePct],
    ['Protected target', p.protectedTarget],
    ['Attribute', p.attribute],
    ['Hidden (ms)', p.hiddenForMs],
    ['Blurred (ms)', p.blurredForMs],
  ];
  const fields = rawFields.filter(([, v]) => v !== undefined && v !== null && v !== '');

  return (
    <div
      style={{
        border: '1px solid var(--border)',
        borderRadius: 8,
        padding: '0.85rem',
        marginBottom: '0.75rem',
        background: 'var(--surface)',
      }}
    >
      <div style={{ display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: '0.5rem', marginBottom: '0.5rem' }}>
        <div style={{ display: 'flex', gap: '0.45rem', alignItems: 'center' }}>
          <span className="pill pill-blue">{signal.type}</span>
          {signal.ruleId && <span className="pill">{signal.ruleId}</span>}
          <span style={{ fontSize: '0.8rem', fontWeight: 700 }}>{signal.score} pts</span>
        </div>
        <span style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>
          {new Date(signal.serverTime).toLocaleString()}
        </span>
      </div>

      {fields.length > 0 && (
        <dl
          style={{
            display: 'grid',
            gridTemplateColumns: 'repeat(auto-fill, minmax(170px, 1fr))',
            gap: '0.4rem 0.75rem',
            margin: 0,
            fontSize: '0.82rem',
          }}
        >
          {fields.map(([label, val]) => (
            <div key={String(label)}>
              <dt style={{ color: 'var(--text-muted)', fontSize: '0.74rem' }}>{label}</dt>
              <dd style={{ margin: 0, fontWeight: 600, wordBreak: 'break-word' }}>{String(val)}</dd>
            </div>
          ))}
        </dl>
      )}

      <ViewportThumbnail payload={p} />
    </div>
  );
}

export function FlagEvidencePage() {
  const { id: flagId } = useParams<{ id: string }>();
  const queryClient = useQueryClient();

  const [status, setStatus] = useState<'IN_REVIEW' | 'CONFIRMED' | 'DISMISSED'>('IN_REVIEW');
  const [note, setNote] = useState('');
  const [formError, setFormError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [standaloneNote, setStandaloneNote] = useState('');

  const detailQuery = useQuery({
    queryKey: ['flag-detail', flagId],
    enabled: Boolean(flagId),
    queryFn: () => apiClient.get<FlagDetailResponse>(`/api/flags/${flagId}`),
  });

  const reviewMutation = useMutation({
    mutationFn: (body: FlagReviewRequest) =>
      apiClient.patch<FlagReviewResponse>(`/api/flags/${flagId}/review`, body),
    onSuccess: () => {
      setNote('');
      setFormError(null);
      setFieldErrors({});
      void queryClient.invalidateQueries({ queryKey: ['flag-detail', flagId] });
    },
    onError: (err) => {
      if (err instanceof ApiClientError) {
        setFormError(err.message);
        const mapped: Record<string, string> = {};
        for (const issue of err.details) {
          mapped[issue.field] = issue.issue;
        }
        setFieldErrors(mapped);
        if (err.status === 409) {
          void detailQuery.refetch();
        }
      } else {
        setFormError('Failed to submit review.');
      }
    },
  });

  const noteMutation = useMutation({
    mutationFn: (text: string) =>
      apiClient.post<ReviewDto>(`/api/flags/${flagId}/notes`, { note: text }),
    onSuccess: () => {
      setStandaloneNote('');
      setFormError(null);
      void queryClient.invalidateQueries({ queryKey: ['flag-detail', flagId] });
    },
    onError: (err) => {
      setFormError(err instanceof ApiClientError ? err.message : 'Unable to add note.');
    },
  });

  const handleReviewSubmit = (e: FormEvent) => {
    e.preventDefault();
    setFormError(null);
    setFieldErrors({});
    if ((status === 'CONFIRMED' || status === 'DISMISSED') && note.trim().length === 0) {
      setFieldErrors({ note: 'A review note is required when confirming or dismissing a flag.' });
      return;
    }
    reviewMutation.mutate({ status, note: note.trim() || undefined });
  };

  if (detailQuery.isLoading) return <LoadingState message="Loading flag evidence..." />;
  if (detailQuery.isError) {
    return (
      <ErrorState
        message={detailQuery.error instanceof Error ? detailQuery.error.message : 'Unable to load flag.'}
        onRetry={() => void detailQuery.refetch()}
      />
    );
  }
  if (!detailQuery.data) return null;

  const { flag, evidence, context, reviews } = detailQuery.data;

  return (
    <div>
      <div style={{ display: 'flex', gap: '0.6rem', flexWrap: 'wrap', marginBottom: '1rem' }}>
        <Link to={`/proctor/exams/${flag.examId}`} className="btn btn-sm">
          <ArrowLeft size={14} aria-hidden="true" />
          <span>Back to Live Dashboard</span>
        </Link>
        <Link to={`/proctor/sessions/${flag.sessionId}`} className="btn btn-sm">
          <Clock size={14} aria-hidden="true" />
          <span>Session Timeline</span>
        </Link>
      </div>

      <section className="card" style={{ marginBottom: '1rem' }}>
        <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.5rem', alignItems: 'center', marginBottom: '0.6rem' }}>
          <AdvisoryCueLabel />
          <SeverityBadge severity={flag.severity} />
          <FlagStatusBadge status={flag.status} />
          <span className="pill">{flag.ruleId}</span>
          <span style={{ fontWeight: 700, fontSize: '0.9rem' }}>{flag.score} pts</span>
        </div>

        <h1 className="page-title">{flag.title}</h1>
        <p style={{ margin: '0.4rem 0 0.75rem', color: 'var(--text-muted)' }}>{flag.summary}</p>

        <div style={{ fontSize: '0.86rem', color: 'var(--text-muted)', display: 'flex', flexWrap: 'wrap', gap: '1.25rem' }}>
          <span>
            Candidate: <strong>{flag.candidate.displayName}</strong> ({flag.candidate.username})
          </span>
          <span>Signals linked: {flag.signalCount}</span>
          <span>First observed: {new Date(flag.firstSignalAt).toLocaleString()}</span>
          <span>Last observed: {new Date(flag.lastSignalAt).toLocaleString()}</span>
        </div>
      </section>

      <div className="proctor-split">
        <div>
          <section className="card" style={{ marginBottom: '1rem' }}>
            <h2 style={{ margin: '0 0 0.75rem', fontSize: '1.05rem' }}>
              Evidence Signals ({evidence.length})
            </h2>
            {evidence.length === 0 ? (
              <p style={{ color: 'var(--text-muted)', margin: 0 }}>No direct signals attached.</p>
            ) : (
              evidence.map((sig) => <SignalEvidenceCard key={sig.id} signal={sig} />)
            )}
          </section>

          <section className="card">
            <h2 style={{ margin: '0 0 0.75rem', fontSize: '1.05rem' }}>
              Surrounding Context Signals ({context.length})
            </h2>
            {context.length === 0 ? (
              <p style={{ color: 'var(--text-muted)', margin: 0 }}>No surrounding signals recorded.</p>
            ) : (
              <div className="table-wrap">
                <table className="table">
                  <thead>
                    <tr>
                      <th>Time</th>
                      <th>Type</th>
                      <th>Rule / Score</th>
                    </tr>
                  </thead>
                  <tbody>
                    {context.map((sig) => (
                      <tr key={sig.id}>
                        <td>{new Date(sig.serverTime).toLocaleTimeString()}</td>
                        <td>{sig.type}</td>
                        <td>
                          {sig.ruleId ?? '—'} ({sig.score} pts)
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </div>

        <div>
          <section className="card" style={{ marginBottom: '1rem' }}>
            <h2 style={{ margin: '0 0 0.75rem', fontSize: '1.05rem' }}>Proctor Review Decision</h2>

            {formError && (
              <div className="alert alert-error" role="alert">
                {formError}
              </div>
            )}

            <form onSubmit={handleReviewSubmit}>
              <div className="field">
                <label htmlFor="review-status">Set status</label>
                <select
                  id="review-status"
                  className="select"
                  value={status}
                  onChange={(e) => setStatus(e.target.value as 'IN_REVIEW' | 'CONFIRMED' | 'DISMISSED')}
                >
                  <option value="IN_REVIEW">IN_REVIEW</option>
                  <option value="CONFIRMED">CONFIRMED</option>
                  <option value="DISMISSED">DISMISSED</option>
                </select>
              </div>

              <div className="field">
                <label htmlFor="review-note">
                  Review note {(status === 'CONFIRMED' || status === 'DISMISSED') && '(required)'}
                </label>
                <textarea
                  id="review-note"
                  className="textarea"
                  rows={3}
                  maxLength={2000}
                  placeholder="Document your observation and decision..."
                  value={note}
                  onChange={(e) => setNote(e.target.value)}
                />
                {fieldErrors.note && <span className="field-error">{fieldErrors.note}</span>}
              </div>

              <button type="submit" className="btn btn-primary" disabled={reviewMutation.isPending}>
                {reviewMutation.isPending ? 'Saving...' : 'Submit Review'}
              </button>
            </form>

            <hr style={{ border: 0, borderTop: '1px solid var(--border)', margin: '1.25rem 0' }} />

            <form
              onSubmit={(e) => {
                e.preventDefault();
                if (!standaloneNote.trim()) return;
                noteMutation.mutate(standaloneNote.trim());
              }}
            >
              <div className="field">
                <label htmlFor="standalone-note">Add note without changing status</label>
                <div style={{ display: 'flex', gap: '0.5rem' }}>
                  <input
                    id="standalone-note"
                    className="input"
                    placeholder="Add observation note..."
                    value={standaloneNote}
                    onChange={(e) => setStandaloneNote(e.target.value)}
                  />
                  <button
                    type="submit"
                    className="btn"
                    disabled={!standaloneNote.trim() || noteMutation.isPending}
                  >
                    <MessageSquarePlus size={14} aria-hidden="true" />
                    <span>Add Note</span>
                  </button>
                </div>
              </div>
            </form>
          </section>

          <section className="card">
            <h2 style={{ margin: '0 0 0.75rem', fontSize: '1.05rem' }}>
              Review History ({reviews.length})
            </h2>
            {reviews.length === 0 ? (
              <p style={{ color: 'var(--text-muted)', margin: 0 }}>No reviews recorded yet.</p>
            ) : (
              <ul style={{ margin: 0, padding: 0, listStyle: 'none', display: 'flex', flexDirection: 'column', gap: '0.6rem' }}>
                {reviews.map((rev) => (
                  <li
                    key={rev.id}
                    style={{
                      border: '1px solid var(--border)',
                      borderRadius: 8,
                      padding: '0.7rem',
                      background: 'var(--surface-muted)',
                    }}
                  >
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '0.5rem', marginBottom: '0.25rem' }}>
                      <FlagStatusBadge status={rev.statusSet} />
                      <span style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>
                        {new Date(rev.createdAt).toLocaleString()}
                      </span>
                    </div>
                    <div style={{ fontSize: '0.84rem', fontWeight: 600 }}>
                      {rev.reviewer.displayName} ({rev.reviewer.username})
                    </div>
                    {rev.note && <p style={{ margin: '0.25rem 0 0', fontSize: '0.85rem' }}>{rev.note}</p>}
                  </li>
                ))}
              </ul>
            )}
          </section>
        </div>
      </div>
    </div>
  );
}
