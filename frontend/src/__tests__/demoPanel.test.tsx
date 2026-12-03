import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { App } from '../App';
import { AuthProvider } from '../auth/AuthContext';
import { mockDb } from '../mocks/db';

describe('DemoPanel & Signal Scoring Integration (M3)', () => {
  it('renders 5 demo triggers when ?demo=1 and creates HIGH flag for synthetic overlay vs 0-score for benign toast', async () => {
    const cand = mockDb.users.find((u) => u.username === 'candidate1')!;
    mockDb.currentUserId = cand.id;
    const sessionId = '77777777-7777-7777-7777-777777777777';
    mockDb.sessions.push({
      id: sessionId,
      examId: mockDb.exams[0].id,
      candidateId: cand.id,
      status: 'ACTIVE',
      noticeAckedAt: new Date().toISOString(),
      startedAt: new Date().toISOString(),
      endedAt: null,
      lastSignalAt: null,
      riskScore: 0,
      signalCount: 0,
      flagCount: 0,
      nextExpectedSeq: 1,
      processedBatchIds: new Set(),
    });

    const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    const user = userEvent.setup();

    render(
      <QueryClientProvider client={qc}>
        <MemoryRouter initialEntries={[`/candidate/session/${sessionId}/exam?demo=1`]}>
          <AuthProvider>
            <App />
          </AuthProvider>
        </MemoryRouter>
      </QueryClientProvider>,
    );

    expect(await screen.findByRole('heading', { name: /Demo Triggers Panel/i })).toBeInTheDocument();

    // Trigger 2: Benign DOM change -> signal stored, score 0, no flag
    await user.click(screen.getByRole('button', { name: /Benign DOM change/i }));
    await waitFor(() => {
      const sigs = mockDb.signals.filter((s) => s.sessionId === sessionId);
      expect(sigs.length).toBeGreaterThanOrEqual(1);
    }, { timeout: 3000 });
    expect(mockDb.flags.filter((f) => f.sessionId === sessionId)).toHaveLength(0);

    // Trigger 1: Synthetic overlay -> HIGH flag R1_OVERLAY
    await user.click(screen.getByRole('button', { name: /Inject synthetic overlay/i }));
    await waitFor(() => {
      const flags = mockDb.flags.filter((f) => f.sessionId === sessionId);
      expect(flags.some((f) => f.severity === 'HIGH' && f.ruleId === 'R1_OVERLAY')).toBe(true);
    }, { timeout: 3000 });

    // Trigger 5: Simulate tab hidden 8s -> R4_VIS_LONG flag
    await user.click(screen.getByRole('button', { name: /Simulate tab hidden 8s/i }));
    await waitFor(() => {
      const flags = mockDb.flags.filter((f) => f.sessionId === sessionId);
      expect(flags.some((f) => f.ruleId === 'R4_VIS_LONG')).toBe(true);
    }, { timeout: 3000 });

    // Trigger 3: Inject iframe overlay -> R2_IFRAME flag
    await user.click(screen.getByRole('button', { name: /Inject iframe overlay/i }));
    await waitFor(() => {
      const flags = mockDb.flags.filter((f) => f.sessionId === sessionId);
      expect(flags.some((f) => f.ruleId === 'R2_IFRAME')).toBe(true);
    }, { timeout: 3000 });

    // Trigger 4: Tamper protected element -> R3_TAMPER flag
    await user.click(screen.getByRole('button', { name: /Tamper protected element/i }));
    await waitFor(() => {
      const flags = mockDb.flags.filter((f) => f.sessionId === sessionId);
      expect(flags.some((f) => f.ruleId === 'R3_TAMPER')).toBe(true);
    }, { timeout: 3000 });

    // Restore view restores protected element visibility
    await user.click(screen.getByRole('button', { name: /Restore view/i }));
    expect(document.getElementById('exam-questions-container')?.style.display).toBe('');
  });
});
