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

describe('Candidate flow (M2)', () => {
  it('completes exam list -> notice ack -> exam paper -> submit end', async () => {
    mockDb.currentUserId = mockDb.users.find((u) => u.username === 'candidate1')!.id;
    const user = userEvent.setup();
    renderAt('/candidate/exams');

    expect(await screen.findByText(/Demo Page-Integrity Exam/i)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /Start Exam/i }));

    expect(await screen.findByRole('heading', { name: /Page-Integrity Monitoring Notice/i })).toBeInTheDocument();
    expect(screen.getByText(/What IS collected/i)).toBeInTheDocument();
    expect(screen.getByText(/What is NOT collected/i)).toBeInTheDocument();

    const startBtn = screen.getByRole('button', { name: /I understand, start/i });
    expect(startBtn).toBeDisabled();

    await user.click(screen.getByRole('checkbox'));
    expect(startBtn).toBeEnabled();
    await user.click(startBtn);

    expect(await screen.findByText(/Page integrity monitoring is on/i)).toBeInTheDocument();
    expect(screen.getByText(/Which HTTP status code/i)).toBeInTheDocument();

    // Select an answer and end exam
    await user.click(screen.getByLabelText('401 Unauthorized'));
    await user.click(screen.getByRole('button', { name: /Submit & End Exam/i }));

    expect(await screen.findByRole('heading', { name: /Exam Session Submitted/i })).toBeInTheDocument();
  });

  it('redirects candidate back to notice page if paper is accessed before ack', async () => {
    mockDb.currentUserId = mockDb.users.find((u) => u.username === 'candidate1')!.id;
    const exam = mockDb.exams[0];
    mockDb.sessions.push({
      id: '99999999-9999-9999-9999-999999999999',
      examId: exam.id,
      candidateId: mockDb.currentUserId,
      status: 'CREATED',
      noticeAckedAt: null,
      startedAt: null,
      endedAt: null,
      lastSignalAt: null,
      riskScore: 0,
      signalCount: 0,
      flagCount: 0,
      nextExpectedSeq: 1,
      processedBatchIds: new Set(),
    });

    renderAt('/candidate/session/99999999-9999-9999-9999-999999999999/exam');
    expect(await screen.findByRole('heading', { name: /Page-Integrity Monitoring Notice/i })).toBeInTheDocument();
  });
});
