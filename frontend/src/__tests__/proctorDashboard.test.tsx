import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { App } from '../App';
import { AuthProvider } from '../auth/AuthContext';
import { mockDb } from '../mocks/db';
import { createMockFlagEvent, fakeStompBus } from '../mocks/fakeStomp';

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

describe('Proctor Live Dashboard (M4)', () => {
  it('lists assigned exams and opens live dashboard with flags, sessions, filters, and live WS flag updates', async () => {
    const proctor = mockDb.users.find((u) => u.username === 'proctor1')!;
    mockDb.currentUserId = proctor.id;

    const user = userEvent.setup();
    renderAt('/proctor/exams');

    expect(await screen.findByText(/Demo Page-Integrity Exam/i)).toBeInTheDocument();
    await user.click(screen.getAllByRole('link', { name: /Open Live Dashboard/i })[0]);

    expect(await screen.findByRole('heading', { name: /Advisory Flags Feed/i })).toBeInTheDocument();
    expect(screen.getByText(/Review cue — not proof/i)).toBeInTheDocument();
    expect(screen.getByText(/Fixed translucent overlay observed above exam content/i)).toBeInTheDocument();
    expect(screen.getAllByText(/Candidate 2/i).length).toBeGreaterThan(0);

    // Filter flags by severity LOW
    await user.selectOptions(screen.getByLabelText(/Filter flags by severity/i), 'LOW');
    expect(screen.queryByText(/Fixed translucent overlay observed above exam content/i)).not.toBeInTheDocument();

    // Clear severity filter and verify live WebSocket FLAG_CREATED pushes onto feed
    await user.selectOptions(screen.getByLabelText(/Filter flags by severity/i), '');
    const exam = mockDb.exams[0];
    const cand = mockDb.userRef(mockDb.users.find((u) => u.username === 'candidate3')!.id)!;
    const liveFlag = createMockFlagEvent(exam.id, exam, cand, mockDb.sessions[1].id);
    liveFlag.title = 'Live WS Synthetic Overlay Cue';

    act(() => {
      fakeStompBus.emitFlagEvent('FLAG_CREATED', exam.id, liveFlag);
    });

    expect(await screen.findByRole('heading', { name: /Live WS Synthetic Overlay Cue/i })).toBeInTheDocument();
    expect(screen.getByText(/1 new \(clear\)/i)).toBeInTheDocument();
  });
});
