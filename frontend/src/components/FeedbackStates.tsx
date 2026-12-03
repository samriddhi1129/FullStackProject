import { Link } from 'react-router-dom';
import { AlertCircle, Inbox, Loader2, ShieldAlert } from 'lucide-react';
import { useAuth, defaultRouteForRole } from '../auth/AuthContext';

export function LoadingState({ message = 'Loading...' }: { message?: string }) {
  return (
    <div className="card" role="status" aria-live="polite" style={{ display: 'flex', alignItems: 'center', gap: '0.75rem' }}>
      <Loader2 size={18} aria-hidden="true" />
      <span>{message}</span>
    </div>
  );
}

export function EmptyState({
  title,
  description,
  action,
}: {
  title: string;
  description?: string;
  action?: React.ReactNode;
}) {
  return (
    <div className="card" style={{ textAlign: 'center', padding: '2.25rem 1.5rem' }}>
      <Inbox size={28} aria-hidden="true" style={{ color: 'var(--text-muted)', marginBottom: '0.5rem' }} />
      <h3 style={{ margin: '0 0 0.35rem', fontSize: '1.05rem' }}>{title}</h3>
      {description && <p style={{ margin: '0 0 1rem', color: 'var(--text-muted)' }}>{description}</p>}
      {action}
    </div>
  );
}

export function ErrorState({
  title = 'Unable to load data',
  message,
  onRetry,
}: {
  title?: string;
  message: string;
  onRetry?: () => void;
}) {
  return (
    <div className="alert alert-error" role="alert">
      <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', fontWeight: 700 }}>
        <AlertCircle size={18} aria-hidden="true" />
        <span>{title}</span>
      </div>
      <p style={{ margin: '0.4rem 0 0' }}>{message}</p>
      {onRetry && (
        <button type="button" className="btn btn-sm" style={{ marginTop: '0.75rem' }} onClick={onRetry}>
          Retry
        </button>
      )}
    </div>
  );
}

export function ForbiddenPage({ message }: { message?: string }) {
  const { user } = useAuth();
  const home = user ? defaultRouteForRole(user.role) : '/login';

  return (
    <div className="card" style={{ maxWidth: 520, margin: '2rem auto', textAlign: 'center', padding: '2rem' }}>
      <ShieldAlert size={36} aria-hidden="true" style={{ color: 'var(--danger)', marginBottom: '0.75rem' }} />
      <h1 style={{ margin: '0 0 0.5rem', fontSize: '1.35rem' }}>Access Restricted (403)</h1>
      <p style={{ color: 'var(--text-muted)', margin: '0 0 1.25rem' }}>
        {message ?? 'Your account role does not have permission to view this page.'}
      </p>
      <Link to={home} className="btn btn-primary">
        Return to your workspace
      </Link>
    </div>
  );
}
