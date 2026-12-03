import { useState } from 'react';
import { Navigate, Outlet, Route, Routes } from 'react-router-dom';
import type { Role } from './api/types';
import { defaultRouteForRole, useAuth } from './auth/AuthContext';
import { AppShell } from './components/AppShell';
import { ForbiddenPage, LoadingState } from './components/FeedbackStates';
import { LoginPage } from './pages/LoginPage';
import type { WsConnectionStatus } from './mocks/fakeStomp';

function RequireAuth({ allowedRoles }: { allowedRoles?: Role[] }) {
  const { user, loading } = useAuth();

  if (loading) {
    return (
      <div className="main-content">
        <LoadingState message="Checking session..." />
      </div>
    );
  }
  if (!user) {
    return <Navigate to="/login" replace />;
  }
  if (allowedRoles && !allowedRoles.includes(user.role)) {
    return <ForbiddenPage />;
  }
  return <Outlet />;
}

function HomeRedirect() {
  const { user, loading } = useAuth();
  if (loading) {
    return (
      <div className="main-content">
        <LoadingState message="Loading workspace..." />
      </div>
    );
  }
  if (!user) return <Navigate to="/login" replace />;
  return <Navigate to={defaultRouteForRole(user.role)} replace />;
}

function PlaceholderView({ title }: { title: string }) {
  return (
    <div className="card">
      <h1 className="page-title">{title}</h1>
      <p className="page-subtitle">Workspace route scaffold ready.</p>
    </div>
  );
}

export function App() {
  const [wsStatus] = useState<WsConnectionStatus>('disconnected');

  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/" element={<HomeRedirect />} />

      <Route element={<RequireAuth />}>
        <Route element={<AppShell wsStatus={wsStatus} />}>
          <Route element={<RequireAuth allowedRoles={['ADMIN']} />}>
            <Route path="/admin/exams" element={<PlaceholderView title="Admin Exams" />} />
            <Route path="/admin/exams/:id" element={<PlaceholderView title="Admin Exam Detail" />} />
            <Route path="/admin/users" element={<PlaceholderView title="Admin Users" />} />
            <Route path="/admin/loadtest" element={<PlaceholderView title="Admin Load Test" />} />
          </Route>

          <Route element={<RequireAuth allowedRoles={['PROCTOR', 'ADMIN']} />}>
            <Route path="/proctor/exams" element={<PlaceholderView title="Proctor Assigned Exams" />} />
            <Route path="/proctor/exams/:id" element={<PlaceholderView title="Proctor Live Dashboard" />} />
            <Route path="/proctor/flags/:id" element={<PlaceholderView title="Flag Evidence" />} />
            <Route path="/proctor/sessions/:id" element={<PlaceholderView title="Session Timeline" />} />
          </Route>

          <Route element={<RequireAuth allowedRoles={['CANDIDATE']} />}>
            <Route path="/candidate/exams" element={<PlaceholderView title="Candidate Exams" />} />
            <Route path="/candidate/session/:id/notice" element={<PlaceholderView title="Monitoring Notice" />} />
            <Route path="/candidate/session/:id/exam" element={<PlaceholderView title="Demo Exam" />} />
          </Route>
        </Route>
      </Route>

      <Route path="*" element={<HomeRedirect />} />
    </Routes>
  );
}
