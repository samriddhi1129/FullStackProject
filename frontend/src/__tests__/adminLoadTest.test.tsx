import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { App } from '../App';
import { AuthProvider } from '../auth/AuthContext';
import { mockDb } from '../mocks/db';

function renderAt(path: string) {
  const qc = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={[path]}>
        <AuthProvider>
          <App />
        </AuthProvider>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe('Admin Load Test Page (M7)', () => {
  it('seeds a loadtest cohort, displays results list and PASS/FAIL report detail with latency chart', async () => {
    mockDb.currentUserId = mockDb.users.find((u) => u.username === 'admin')!.id;
    const user = userEvent.setup();
    renderAt('/admin/loadtest');

    expect(await screen.findByRole('heading', { name: /Load Test Runner & Results/i })).toBeInTheDocument();
    expect(await screen.findByText(/Report 20261203-141500/i)).toBeInTheDocument();
    expect(screen.getByText(/Ingest Latency Percentiles/i)).toBeInTheDocument();
    expect(screen.getByText(/WebSocket Delivery Lag Percentiles/i)).toBeInTheDocument();

    // Switch to FAIL report
    await user.click(screen.getByRole('button', { name: '20261203-110200' }));
    expect(await screen.findByText(/Report 20261203-110200/i)).toBeInTheDocument();

    // Toggle markdown summary
    await user.click(screen.getByRole('button', { name: /summary/i }));
    expect(await screen.findByText(/H2 single-writer contention/i)).toBeInTheDocument();

    // Seed cohort and clean up
    await user.click(screen.getByRole('button', { name: /Seed Load Test Cohort/i }));
    expect(await screen.findByText(/Seeded Exam Ready/i)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /Cleanup Seeded Exam/i }));
    expect(screen.queryByText(/Seeded Exam Ready/i)).not.toBeInTheDocument();
  });
});
