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

describe('Flag Evidence & Session Timeline (M5)', () => {
  it('displays flag evidence with viewport preview and validates note on CONFIRM', async () => {
    mockDb.currentUserId = mockDb.users.find((u) => u.username === 'proctor1')!.id;
    const flagId = mockDb.flags[0].id;
    const user = userEvent.setup();

    renderAt(`/proctor/flags/${flagId}`);

    expect(await screen.findByText(/Review cue — not proof/i)).toBeInTheDocument();
    expect(screen.getByLabelText(/Viewport element footprint preview/i)).toBeInTheDocument();

    // Selecting CONFIRMED without note triggers validation message
    await user.selectOptions(screen.getByLabelText(/Set status/i), 'CONFIRMED');
    await user.click(screen.getByRole('button', { name: /Submit Review/i }));
    expect(await screen.findByText(/A review note is required/i)).toBeInTheDocument();

    // Enter note and submit -> updates review history
    await user.type(screen.getByLabelText(/Review note/i), 'Confirmed fixed full-viewport overlay cue');
    await user.click(screen.getByRole('button', { name: /Submit Review/i }));

    expect(await screen.findByText(/Confirmed fixed full-viewport overlay cue/i)).toBeInTheDocument();
  });

  it('renders session timeline and toggles benign signals', async () => {
    mockDb.currentUserId = mockDb.users.find((u) => u.username === 'proctor1')!.id;
    const sessionId = mockDb.sessions[0].id;
    const user = userEvent.setup();

    renderAt(`/proctor/sessions/${sessionId}`);

    expect(await screen.findByRole('heading', { name: /Session Timeline/i })).toBeInTheDocument();
    expect(screen.queryByText(/WINDOW_FOCUS \(BENIGN\)/i)).not.toBeInTheDocument();

    await user.click(screen.getByLabelText(/Include benign signals/i));
    expect(await screen.findByText(/WINDOW_FOCUS \(BENIGN\)/i)).toBeInTheDocument();
  });
});
