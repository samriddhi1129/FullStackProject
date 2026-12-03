import { useEffect, useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { BarChart3, CheckCircle2, FileText, Play, Trash2, XCircle } from 'lucide-react';
import { apiClient, ApiClientError } from '../../api/client';
import type { LoadTestReportDto, LoadTestSeedRequest, LoadTestSeedResponse } from '../../api/types';
import { EmptyState, ErrorState, LoadingState } from '../../components/FeedbackStates';

function VerdictBadge({ verdict }: { verdict?: 'PASS' | 'FAIL' }) {
  if (!verdict) return null;
  if (verdict === 'PASS') {
    return (
      <span className="pill pill-green" aria-label="Verdict PASS">
        <CheckCircle2 size={13} aria-hidden="true" />
        <span>PASS</span>
      </span>
    );
  }
  return (
    <span className="pill pill-red" aria-label="Verdict FAIL">
      <XCircle size={13} aria-hidden="true" />
      <span>FAIL</span>
    </span>
  );
}

function LatencyBarChart({
  title,
  bars,
  thresholdMs,
}: {
  title: string;
  bars: Array<{ label: string; value: number; color: string }>;
  thresholdMs?: number;
}) {
  const maxVal = Math.max(1, thresholdMs ?? 0, ...bars.map((b) => b.value));

  return (
    <div className="card">
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.75rem' }}>
        <h3 style={{ margin: 0, fontSize: '0.98rem' }}>{title}</h3>
        {thresholdMs !== undefined && (
          <span className="pill">Threshold p95 ≤ {thresholdMs} ms</span>
        )}
      </div>

      <div style={{ display: 'flex', flexDirection: 'column', gap: '0.6rem' }}>
        {bars.map((bar) => {
          const pct = Math.min(100, Math.round((bar.value / maxVal) * 100));
          return (
            <div key={bar.label}>
              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.82rem', marginBottom: '0.2rem' }}>
                <span>{bar.label}</span>
                <strong>{bar.value.toFixed(1)} ms</strong>
              </div>
              <div
                style={{
                  height: 12,
                  background: 'var(--surface-muted)',
                  borderRadius: 999,
                  overflow: 'hidden',
                  border: '1px solid var(--border)',
                }}
              >
                <div
                  style={{
                    width: `${pct}%`,
                    height: '100%',
                    background: bar.color,
                    borderRadius: 999,
                  }}
                />
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
}

export function AdminLoadTestPage() {
  const queryClient = useQueryClient();

  const [sessions, setSessions] = useState(500);
  const [proctors, setProctors] = useState(3);
  const [examTitle, setExamTitle] = useState('');
  const [seedResult, setSeedResult] = useState<LoadTestSeedResponse | null>(null);
  const [seedError, setSeedError] = useState<string | null>(null);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [showMarkdown, setShowMarkdown] = useState(false);

  const resultsQuery = useQuery({
    queryKey: ['admin-loadtest-results'],
    queryFn: () => apiClient.get<LoadTestReportDto[]>('/api/admin/loadtest/results'),
  });

  useEffect(() => {
    if (!selectedId && resultsQuery.data && resultsQuery.data.length > 0) {
      setSelectedId(resultsQuery.data[0].id);
    }
  }, [resultsQuery.data, selectedId]);

  const detailQuery = useQuery({
    queryKey: ['admin-loadtest-detail', selectedId],
    enabled: Boolean(selectedId),
    queryFn: () => apiClient.get<LoadTestReportDto>(`/api/admin/loadtest/results/${selectedId}`),
  });

  const seedMutation = useMutation({
    mutationFn: (body: LoadTestSeedRequest) =>
      apiClient.post<LoadTestSeedResponse>('/api/admin/loadtest/seed', body),
    onSuccess: (res) => {
      setSeedError(null);
      setSeedResult(res);
      void queryClient.invalidateQueries({ queryKey: ['admin-exams'] });
    },
    onError: (err) => {
      setSeedError(err instanceof ApiClientError ? err.message : 'Failed to seed load test.');
    },
  });

  const cleanupMutation = useMutation({
    mutationFn: (examId: string) => apiClient.delete(`/api/admin/loadtest/${examId}`),
    onSuccess: () => {
      setSeedResult(null);
      void queryClient.invalidateQueries({ queryKey: ['admin-exams'] });
    },
    onError: (err) => {
      setSeedError(err instanceof ApiClientError ? err.message : 'Failed to clean up seeded exam.');
    },
  });

  const handleSeedSubmit = (e: FormEvent) => {
    e.preventDefault();
    setSeedError(null);
    seedMutation.mutate({
      sessions: Number(sessions),
      proctors: Number(proctors),
      examTitle: examTitle.trim() || undefined,
    });
  };

  const detail = detailQuery.data;

  return (
    <div>
      <div className="page-header">
        <div>
          <h1 className="page-title">Load Test Runner & Results</h1>
          <p className="page-subtitle">
            Seed synthetic cohorts, inspect p50/p95/p99 ingest latency and WebSocket lag, and verify PASS/FAIL thresholds.
          </p>
        </div>
      </div>

      <div className="proctor-split" style={{ marginBottom: '1.25rem' }}>
        <section className="card">
          <h2 style={{ marginTop: 0, fontSize: '1.05rem' }}>Seed Synthetic Load Test</h2>
          {seedError && (
            <div className="alert alert-error" role="alert">
              {seedError}
            </div>
          )}

          <form onSubmit={handleSeedSubmit}>
            <div className="grid-2">
              <div className="field">
                <label htmlFor="lt-sessions">Sessions</label>
                <input
                  id="lt-sessions"
                  type="number"
                  min={1}
                  max={2000}
                  className="input"
                  required
                  value={sessions}
                  onChange={(e) => setSessions(Number(e.target.value))}
                />
              </div>

              <div className="field">
                <label htmlFor="lt-proctors">Proctors</label>
                <input
                  id="lt-proctors"
                  type="number"
                  min={1}
                  max={20}
                  className="input"
                  required
                  value={proctors}
                  onChange={(e) => setProctors(Number(e.target.value))}
                />
              </div>
            </div>

            <div className="field">
              <label htmlFor="lt-title">Exam title (optional)</label>
              <input
                id="lt-title"
                className="input"
                placeholder="Load Test Exam"
                value={examTitle}
                onChange={(e) => setExamTitle(e.target.value)}
              />
            </div>

            <button type="submit" className="btn btn-primary" disabled={seedMutation.isPending}>
              <Play size={14} aria-hidden="true" />
              <span>{seedMutation.isPending ? 'Seeding...' : 'Seed Load Test Cohort'}</span>
            </button>
          </form>

          {seedResult && (
            <div className="alert alert-success" style={{ marginTop: '1rem', marginBottom: 0 }}>
              <div style={{ fontWeight: 700, marginBottom: '0.35rem' }}>Seeded Exam Ready</div>
              <div style={{ fontSize: '0.84rem' }}>
                Exam ID: <code>{seedResult.examId}</code>
                <br />
                Candidate prefix: <code>{seedResult.candidateUsernamePrefix}</code> · Password:{' '}
                <code>{seedResult.password}</code>
                <br />
                Proctors: <code>{seedResult.proctorUsernames.join(', ') || 'none'}</code>
              </div>
              <button
                type="button"
                className="btn btn-sm"
                style={{ marginTop: '0.6rem' }}
                disabled={cleanupMutation.isPending}
                onClick={() => cleanupMutation.mutate(seedResult.examId)}
              >
                <Trash2 size={13} aria-hidden="true" />
                <span>Cleanup Seeded Exam</span>
              </button>
            </div>
          )}
        </section>

        <section className="card">
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', marginBottom: '0.75rem' }}>
            <BarChart3 size={18} color="#1d4ed8" aria-hidden="true" />
            <h2 style={{ margin: 0, fontSize: '1.05rem' }}>Recorded Load Test Runs</h2>
          </div>

          {resultsQuery.isLoading && <LoadingState message="Loading results..." />}
          {resultsQuery.isError && (
            <ErrorState
              message={resultsQuery.error instanceof Error ? resultsQuery.error.message : 'Unable to load results.'}
              onRetry={() => void resultsQuery.refetch()}
            />
          )}
          {resultsQuery.data && resultsQuery.data.length === 0 && (
            <EmptyState title="No load test reports found" description="Run loadtest/run.sh to generate a report." />
          )}

          {resultsQuery.data && resultsQuery.data.length > 0 && (
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    <th>Run ID</th>
                    <th>Sessions</th>
                    <th>p95 Ingest</th>
                    <th>Err %</th>
                    <th>Verdict</th>
                  </tr>
                </thead>
                <tbody>
                  {resultsQuery.data.map((run) => (
                    <tr
                      key={run.id}
                      style={{
                        background: run.id === selectedId ? 'var(--primary-soft)' : undefined,
                      }}
                    >
                      <td>
                        <button
                          type="button"
                          className="btn btn-sm"
                          onClick={() => {
                            setSelectedId(run.id);
                            setShowMarkdown(false);
                          }}
                        >
                          {run.id}
                        </button>
                      </td>
                      <td>{run.config.sessions}</td>
                      <td>{run.summary.ingestLatencyMs.p95.toFixed(1)} ms</td>
                      <td>{run.summary.errorRatePct.toFixed(2)}%</td>
                      <td>
                        <VerdictBadge verdict={run.verdict} />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      </div>

      {detailQuery.isLoading && selectedId && <LoadingState message="Loading report details..." />}
      {detailQuery.isError && (
        <ErrorState
          message={detailQuery.error instanceof Error ? detailQuery.error.message : 'Unable to load report.'}
          onRetry={() => void detailQuery.refetch()}
        />
      )}

      {detail && (
        <section className="card" aria-label="Load test report detail">
          <div className="page-header">
            <div>
              <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem', flexWrap: 'wrap' }}>
                <h2 style={{ margin: 0, fontSize: '1.2rem' }}>Report {detail.id}</h2>
                <VerdictBadge verdict={detail.verdict} />
                <span className="pill">DB: {detail.summary.app.db}</span>
                <span className="pill">{detail.summary.app.jvm}</span>
              </div>
              <p className="page-subtitle">
                Started: {new Date(detail.startedAt).toLocaleString()} · {detail.config.sessions} sessions ·{' '}
                {detail.config.durationSec}s · interval {detail.config.batchIntervalMs}ms
              </p>
            </div>

            <button
              type="button"
              className="btn btn-sm"
              onClick={() => setShowMarkdown((v) => !v)}
            >
              <FileText size={14} aria-hidden="true" />
              <span>{showMarkdown ? 'Hide .md summary' : `View ${detail.id}.md summary`}</span>
            </button>
          </div>

          <div className="grid-4" style={{ marginBottom: '1rem' }}>
            <div className="card">
              <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>Total Requests</div>
              <div style={{ fontSize: '1.35rem', fontWeight: 700 }}>{detail.summary.requests.toLocaleString()}</div>
              <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>
                {detail.summary.throughputReqPerSec.toFixed(1)} req/s
              </div>
            </div>

            <div className="card">
              <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>Error Rate</div>
              <div style={{ fontSize: '1.35rem', fontWeight: 700 }}>{detail.summary.errorRatePct.toFixed(2)}%</div>
              <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>
                Threshold ≤ {detail.thresholds.errorRatePct}% ({detail.summary.errors} errors)
              </div>
            </div>

            <div className="card">
              <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>Signals Ingested</div>
              <div style={{ fontSize: '1.35rem', fontWeight: 700 }}>{detail.summary.signalsIngested.toLocaleString()}</div>
              <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>
                Flags raised: {detail.summary.flagsRaised.toLocaleString()}
              </div>
            </div>

            <div className="card">
              <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>WS Lag p95</div>
              <div style={{ fontSize: '1.35rem', fontWeight: 700 }}>{detail.summary.wsLagMs.p95.toFixed(1)} ms</div>
              <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)' }}>
                Threshold ≤ {detail.thresholds.wsLagP95Ms} ms
              </div>
            </div>
          </div>

          <div className="grid-2" style={{ marginBottom: '1rem' }}>
            <LatencyBarChart
              title="Ingest Latency Percentiles"
              thresholdMs={detail.thresholds.p95Ms}
              bars={[
                { label: 'p50', value: detail.summary.ingestLatencyMs.p50, color: '#1d4ed8' },
                {
                  label: 'p95',
                  value: detail.summary.ingestLatencyMs.p95,
                  color: detail.summary.ingestLatencyMs.p95 <= detail.thresholds.p95Ms ? '#15803d' : '#b91c1c',
                },
                { label: 'p99', value: detail.summary.ingestLatencyMs.p99, color: '#b45309' },
                { label: 'max', value: detail.summary.ingestLatencyMs.max, color: '#4b5563' },
              ]}
            />

            <LatencyBarChart
              title="WebSocket Delivery Lag Percentiles"
              thresholdMs={detail.thresholds.wsLagP95Ms}
              bars={[
                { label: 'p50', value: detail.summary.wsLagMs.p50, color: '#1d4ed8' },
                {
                  label: 'p95',
                  value: detail.summary.wsLagMs.p95,
                  color: detail.summary.wsLagMs.p95 <= detail.thresholds.wsLagP95Ms ? '#15803d' : '#b91c1c',
                },
                { label: 'p99', value: detail.summary.wsLagMs.p99, color: '#b45309' },
              ]}
            />
          </div>

          <div className="table-wrap" style={{ marginBottom: showMarkdown ? '1rem' : 0 }}>
            <table className="table">
              <thead>
                <tr>
                  <th>Metric</th>
                  <th>p50</th>
                  <th>p95</th>
                  <th>p99</th>
                  <th>max</th>
                  <th>p95 Threshold</th>
                </tr>
              </thead>
              <tbody>
                <tr>
                  <td><strong>Ingest latency</strong></td>
                  <td>{detail.summary.ingestLatencyMs.p50} ms</td>
                  <td>{detail.summary.ingestLatencyMs.p95} ms</td>
                  <td>{detail.summary.ingestLatencyMs.p99} ms</td>
                  <td>{detail.summary.ingestLatencyMs.max} ms</td>
                  <td>≤ {detail.thresholds.p95Ms} ms</td>
                </tr>
                <tr>
                  <td><strong>WebSocket lag</strong></td>
                  <td>{detail.summary.wsLagMs.p50} ms</td>
                  <td>{detail.summary.wsLagMs.p95} ms</td>
                  <td>{detail.summary.wsLagMs.p99} ms</td>
                  <td>—</td>
                  <td>≤ {detail.thresholds.wsLagP95Ms} ms</td>
                </tr>
              </tbody>
            </table>
          </div>

          {showMarkdown && (
            <div style={{ background: 'var(--surface-muted)', padding: '1rem', borderRadius: 8, border: '1px solid var(--border)' }}>
              <div style={{ fontSize: '0.78rem', color: 'var(--text-muted)', marginBottom: '0.4rem' }}>
                Summary file: <code>loadtest/results/{detail.id}.md</code>
              </div>
              <pre style={{ margin: 0, whiteSpace: 'pre-wrap', fontFamily: 'inherit', fontSize: '0.88rem' }}>
                {detail.markdownSummary ??
                  `# Load Test Report ${detail.id}\n- Verdict: ${detail.verdict}\n- Sessions: ${detail.config.sessions}\n- p95 Ingest: ${detail.summary.ingestLatencyMs.p95} ms\n- Error Rate: ${detail.summary.errorRatePct}%`}
              </pre>
            </div>
          )}
        </section>
      )}
    </div>
  );
}
