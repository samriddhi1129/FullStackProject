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

describe('Admin Flows (M6)', () => {
  it('creates an exam, handles 409 activation guard until proctor+candidate assigned, and views overview/audit', async () => {
    mockDb.currentUserId = mockDb.users.find((u) => u.username === 'admin')!.id;
    const user = userEvent.setup();
    renderAt('/admin/exams');

    expect(await screen.findByRole('heading', { name: /Exam Administration/i })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /New exam/i }));

    await user.type(screen.getByLabelText(/^Title$/i), 'Networks Final Exam');
    await user.click(screen.getByRole('button', { name: /Create Exam/i }));

    const examLink = await screen.findByRole('link', { name: /Networks Final Exam/i });
    await user.click(examLink);

    expect(await screen.findByRole('button', { name: /Activate Exam/i })).toBeInTheDocument();

    // Try activating before assigning -> 409 CONFLICT message
    await user.click(screen.getByRole('button', { name: /Activate Exam/i }));
    await user.click(screen.getByRole('button', { name: /Confirm ACTIVE/i }));
    expect(await screen.findByRole('alert')).toHaveTextContent(/At least 1 proctor and 1 candidate/i);

    // Assign proctor1
    await user.click(screen.getByRole('tab', { name: /Assignments/i }));
    await screen.findByText(/Assign Proctors & Candidates/i);
    await user.click(screen.getByLabelText(/Proctor One/i));
    await user.click(screen.getByRole('button', { name: /Assign Selected/i }));
    expect(await screen.findByText(/Assigned 1 user\(s\)/i)).toBeInTheDocument();

    // Assign candidate1
    await user.selectOptions(screen.getByLabelText(/Assignment role/i), 'CANDIDATE');
    await user.click(await screen.findByLabelText(/Candidate 1/i));
    await user.click(screen.getByRole('button', { name: /Assign Selected/i }));
    expect(await screen.findByText(/Assigned 1 user\(s\)/i)).toBeInTheDocument();

    // Now activate succeeds
    await user.click(screen.getByRole('button', { name: /Activate Exam/i }));
    await user.click(screen.getByRole('button', { name: /Confirm ACTIVE/i }));
    expect(await screen.findByText(/Exam status updated to ACTIVE/i)).toBeInTheDocument();

    // Overview & Audit tabs
    await user.click(screen.getByRole('tab', { name: /Overview/i }));
    expect(await screen.findByText(/Proctors Assigned/i)).toBeInTheDocument();

    await user.click(screen.getByRole('tab', { name: /Audit/i }));
    expect(await screen.findByText(/EXAM_STATUS_CHANGED/i)).toBeInTheDocument();
  });

  it('lists and creates users on /admin/users', async () => {
    mockDb.currentUserId = mockDb.users.find((u) => u.username === 'admin')!.id;
    const user = userEvent.setup();
    renderAt('/admin/users');

    expect(await screen.findByRole('heading', { name: /User Management/i })).toBeInTheDocument();
    await user.type(screen.getByLabelText(/^Username$/i), 'proctor99');
    await user.type(screen.getByLabelText(/Display name/i), 'Proctor Ninety-Nine');
    await user.type(screen.getByLabelText(/Password/i), 'secretpass1');
    await user.selectOptions(screen.getByLabelText(/^Role$/i), 'PROCTOR');
    await user.click(screen.getByRole('button', { name: /Create User/i }));

    expect(await screen.findByText(/Created user "proctor99"/i)).toBeInTheDocument();
  });
});
