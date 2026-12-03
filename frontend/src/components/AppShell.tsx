import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { Activity, LogOut, ShieldCheck, Wifi } from 'lucide-react';
import { useAuth } from '../auth/AuthContext';
import type { Role } from '../api/types';
import type { WsConnectionStatus } from '../mocks/fakeStomp';

interface NavItem {
  to: string;
  label: string;
}

const NAV_BY_ROLE: Record<Role, NavItem[]> = {
  ADMIN: [
    { to: '/admin/exams', label: 'Exams' },
    { to: '/admin/users', label: 'Users' },
    { to: '/admin/loadtest', label: 'Load Test' },
  ],
  PROCTOR: [{ to: '/proctor/exams', label: 'Assigned Exams' }],
  CANDIDATE: [{ to: '/candidate/exams', label: 'My Exams' }],
};

export function AppShell({ wsStatus }: { wsStatus?: WsConnectionStatus }) {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  const healthQuery = useQuery({
    queryKey: ['actuator-health'],
    queryFn: async () => {
      const res = await fetch('/actuator/health', { credentials: 'include' });
      if (!res.ok) throw new Error('Health check failed');
      return (await res.json()) as { status: string };
    },
    refetchInterval: 30_000,
    retry: false,
  });

  const handleLogout = async () => {
    await logout();
    navigate('/login', { replace: true });
  };

  if (!user) return null;

  const restUp = healthQuery.data?.status === 'UP';
  const navItems = NAV_BY_ROLE[user.role];

  return (
    <div className="app-shell">
      <a href="#main-content" className="skip-link">
        Skip to main content
      </a>
      <header className="topbar">
        <div className="topbar-left">
          <div className="brand">
            <ShieldCheck size={20} color="#1d4ed8" aria-hidden="true" />
            <span>ExamGuard</span>
          </div>
          <nav className="nav-links" aria-label="Main navigation">
            {navItems.map((item) => (
              <NavLink
                key={item.to}
                to={item.to}
                className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}
              >
                {item.label}
              </NavLink>
            ))}
          </nav>
        </div>

        <div className="topbar-right">
          <div className="conn-badges" aria-label="Connection status">
            <span className={restUp ? 'pill pill-green' : 'pill pill-amber'}>
              <Activity size={12} aria-hidden="true" />
              <span>REST: {healthQuery.isLoading ? 'Checking' : restUp ? 'OK' : 'Degraded'}</span>
            </span>
            {user.role !== 'CANDIDATE' && (
              <span
                className={
                  wsStatus === 'connected'
                    ? 'pill pill-green'
                    : wsStatus === 'reconnecting' || wsStatus === 'connecting'
                      ? 'pill pill-amber'
                      : wsStatus === 'error'
                        ? 'pill pill-red'
                        : 'pill'
                }
              >
                <Wifi size={12} aria-hidden="true" />
                <span>WS: {wsStatus ?? 'idle'}</span>
              </span>
            )}
          </div>

          <div style={{ fontSize: '0.85rem', color: 'var(--text-muted)' }}>
            <strong>{user.displayName}</strong> <span className="pill">{user.role}</span>
          </div>

          <button type="button" className="btn btn-sm" onClick={handleLogout}>
            <LogOut size={14} aria-hidden="true" />
            <span>Logout</span>
          </button>
        </div>
      </header>

      <main id="main-content" className="main-content">
        <Outlet />
      </main>
    </div>
  );
}
