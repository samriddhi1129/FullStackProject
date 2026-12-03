import { useState } from 'react';
import { Navigate, Outlet, Route, Routes } from 'react-router-dom';
import type { Role } from './api/types';
import { defaultRouteForRole, useAuth } from './auth/AuthContext';
import { AppShell } from './components/AppShell';
import { ForbiddenPage, LoadingState } from './components/FeedbackStates';
import { LoginPage } from './pages/LoginPage';
import { CandidateExamsPage } from './pages/candidate/CandidateExamsPage';
import { CandidateNoticePage } from './pages/candidate/CandidateNoticePage';
import { CandidateExamPage } from './pages/candidate/CandidateExamPage';
import { ProctorExamsPage } from './pages/proctor/ProctorExamsPage';
import { ProctorExamDashboardPage } from './pages/proctor/ProctorExamDashboardPage';
import { FlagEvidencePage } from './pages/proctor/FlagEvidencePage';
import { SessionTimelinePage } from './pages/proctor/SessionTimelinePage';
import { AdminExamsPage } from './pages/admin/AdminExamsPage';
import { AdminExamDetailPage } from './pages/admin/AdminExamDetailPage';
import { AdminUsersPage } from './pages/admin/AdminUsersPage';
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
  const [wsStatus, setWsStatus] = useState<WsConnectionStatus>('disconnected');

  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/" element={<HomeRedirect />} />

      <Route element={<RequireAuth />}>
        <Route element={<AppShell wsStatus={wsStatus} />}>
          <Route element={<RequireAuth allowedRoles={['ADMIN']} />}>
            <Route path="/admin/exams" element={<AdminExamsPage />} />
            <Route path="/admin/exams/:id" element={<AdminExamDetailPage />} />
            <Route path="/admin/users" element={<AdminUsersPage />} />
            <Route path="/admin/loadtest" element={<PlaceholderView title="Admin Load Test" />} />
          </Route>

          <Route element={<RequireAuth allowedRoles={['PROCTOR', 'ADMIN']} />}>
            <Route path="/proctor/exams" element={<ProctorExamsPage />} />
            <Route
              path="/proctor/exams/:id"
              element={<ProctorExamDashboardPage onWsStatusChange={setWsStatus} />}
            />
            <Route path="/proctor/flags/:id" element={<FlagEvidencePage />} />
            <Route path="/proctor/sessions/:id" element={<SessionTimelinePage />} />
          </Route>

          <Route element={<RequireAuth allowedRoles={['CANDIDATE']} />}>
            <Route path="/candidate/exams" element={<CandidateExamsPage />} />
            <Route path="/candidate/session/:id/notice" element={<CandidateNoticePage />} />
            <Route path="/candidate/session/:id/exam" element={<CandidateExamPage />} />
          </Route>
        </Route>
      </Route>

      <Route path="*" element={<HomeRedirect />} />
    </Routes>
  );
}
