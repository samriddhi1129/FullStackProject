import { useState, type FormEvent } from 'react';
import { Navigate, useNavigate } from 'react-router-dom';
import { ShieldCheck } from 'lucide-react';
import { ApiClientError } from '../api/client';
import { defaultRouteForRole, useAuth } from '../auth/AuthContext';

const DEV_ACCOUNTS = [
  { label: 'Admin', username: 'admin', password: 'admin123' },
  { label: 'Proctor 1', username: 'proctor1', password: 'proctor123' },
  { label: 'Candidate 1', username: 'candidate1', password: 'cand123' },
  { label: 'Candidate 2', username: 'candidate2', password: 'cand123' },
];

export function LoginPage() {
  const { user, loading, login } = useAuth();
  const navigate = useNavigate();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  if (!loading && user) {
    return <Navigate to={defaultRouteForRole(user.role)} replace />;
  }

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      const loggedIn = await login(username.trim(), password);
      navigate(defaultRouteForRole(loggedIn.role), { replace: true });
    } catch (err) {
      if (err instanceof ApiClientError) {
        setError(err.message);
      } else {
        setError('Unable to sign in. Please try again.');
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="login-page">
      <div className="card login-card">
        <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem', marginBottom: '0.5rem' }}>
          <ShieldCheck size={24} color="#1d4ed8" aria-hidden="true" />
          <h1 style={{ margin: 0, fontSize: '1.35rem' }}>ExamGuard Sign In</h1>
        </div>
        <p style={{ margin: '0 0 1.25rem', color: 'var(--text-muted)', fontSize: '0.9rem' }}>
          Browser Overlay Detection Dashboard
        </p>

        {error && (
          <div className="alert alert-error" role="alert">
            {error}
          </div>
        )}

        <form onSubmit={handleSubmit}>
          <div className="field">
            <label htmlFor="username">Username</label>
            <input
              id="username"
              name="username"
              className="input"
              autoComplete="username"
              required
              value={username}
              onChange={(e) => setUsername(e.target.value)}
            />
          </div>

          <div className="field">
            <label htmlFor="password">Password</label>
            <input
              id="password"
              name="password"
              type="password"
              className="input"
              autoComplete="current-password"
              required
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
          </div>

          <button type="submit" className="btn btn-primary" style={{ width: '100%' }} disabled={submitting}>
            {submitting ? 'Signing in...' : 'Sign in'}
          </button>
        </form>

        {import.meta.env.DEV && (
          <div className="demo-creds">
            <div style={{ fontSize: '0.8rem', fontWeight: 600, color: 'var(--text-muted)' }}>
              Dev Demo Accounts (quick fill)
            </div>
            <div className="demo-creds-grid">
              {DEV_ACCOUNTS.map((acct) => (
                <button
                  key={acct.username}
                  type="button"
                  className="btn btn-sm"
                  onClick={() => {
                    setUsername(acct.username);
                    setPassword(acct.password);
                  }}
                >
                  {acct.label} ({acct.username})
                </button>
              ))}
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
