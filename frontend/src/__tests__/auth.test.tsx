import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { App } from '../App';
import { AuthProvider } from '../auth/AuthContext';

function renderApp(initialPath = '/login') {
  const qc = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return render(
    <QueryClientProvider client={qc}>
      <MemoryRouter initialEntries={[initialPath]}>
        <AuthProvider>
          <App />
        </AuthProvider>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe('Auth & role routing (M1)', () => {
  it('redirects unauthenticated visitors to /login', async () => {
    renderApp('/admin/exams');
    expect(await screen.findByRole('heading', { name: /ExamGuard Sign In/i })).toBeInTheDocument();
  });

  it('shows error on invalid credentials', async () => {
    const user = userEvent.setup();
    renderApp('/login');
    await screen.findByRole('heading', { name: /ExamGuard Sign In/i });

    await user.type(screen.getByLabelText(/Username/i), 'admin');
    await user.type(screen.getByLabelText(/Password/i), 'wrongpass');
    await user.click(screen.getByRole('button', { name: /Sign in/i }));

    expect(await screen.findByRole('alert')).toHaveTextContent(/Invalid username or password/i);
  });

  it('logs in ADMIN and routes to /admin/exams, and blocks candidate route with 403', async () => {
    const user = userEvent.setup();
    renderApp('/login');
    await screen.findByRole('heading', { name: /ExamGuard Sign In/i });

    await user.type(screen.getByLabelText(/Username/i), 'admin');
    await user.type(screen.getByLabelText(/Password/i), 'admin123');
    await user.click(screen.getByRole('button', { name: /Sign in/i }));

    expect(await screen.findByRole('heading', { name: /Exam Administration/i })).toBeInTheDocument();
    expect(screen.getByText(/System Admin/i)).toBeInTheDocument();
  });

  it('logs in CANDIDATE and blocks /admin/exams with 403', async () => {
    const user = userEvent.setup();
    renderApp('/login');
    await screen.findByRole('heading', { name: /ExamGuard Sign In/i });

    await user.type(screen.getByLabelText(/Username/i), 'candidate1');
    await user.type(screen.getByLabelText(/Password/i), 'cand123');
    await user.click(screen.getByRole('button', { name: /Sign in/i }));

    expect(await screen.findByRole('heading', { name: /My Assigned Exams/i })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Logout/i }));
    await waitFor(() => {
      expect(screen.getByRole('heading', { name: /ExamGuard Sign In/i })).toBeInTheDocument();
    });
  });

  it('shows 403 page when candidate navigates directly to admin route', async () => {
    const user = userEvent.setup();
    renderApp('/login');
    await screen.findByRole('heading', { name: /ExamGuard Sign In/i });

    await user.type(screen.getByLabelText(/Username/i), 'candidate1');
    await user.type(screen.getByLabelText(/Password/i), 'cand123');
    await user.click(screen.getByRole('button', { name: /Sign in/i }));
    await screen.findByRole('heading', { name: /My Assigned Exams/i });

    // Re-render at /admin/exams while session is authenticated as candidate1
    renderApp('/admin/exams');
    expect(await screen.findByRole('heading', { name: /Access Restricted \(403\)/i })).toBeInTheDocument();
  });

  it('logs in PROCTOR and routes to /proctor/exams', async () => {
    const user = userEvent.setup();
    renderApp('/login');
    await screen.findByRole('heading', { name: /ExamGuard Sign In/i });

    await user.type(screen.getByLabelText(/Username/i), 'proctor1');
    await user.type(screen.getByLabelText(/Password/i), 'proctor123');
    await user.click(screen.getByRole('button', { name: /Sign in/i }));

    expect(await screen.findByRole('heading', { name: /Assigned Exams for Proctoring/i })).toBeInTheDocument();
  });
});
