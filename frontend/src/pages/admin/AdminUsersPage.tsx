import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { UserPlus } from 'lucide-react';
import { apiClient, ApiClientError } from '../../api/client';
import type { AuthUserDto, CreateUserRequest, PagedResponse, Role } from '../../api/types';
import { EmptyState, ErrorState, LoadingState } from '../../components/FeedbackStates';

export function AdminUsersPage() {
  const queryClient = useQueryClient();
  const [roleFilter, setRoleFilter] = useState('');
  const [search, setSearch] = useState('');

  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [role, setRole] = useState<Role>('CANDIDATE');
  const [formError, setFormError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [createdBanner, setCreatedBanner] = useState<string | null>(null);

  const usersQuery = useQuery({
    queryKey: ['admin-users', roleFilter, search],
    queryFn: () => {
      const qs = new URLSearchParams({ size: '100' });
      if (roleFilter) qs.set('role', roleFilter);
      if (search.trim()) qs.set('q', search.trim());
      return apiClient.get<PagedResponse<AuthUserDto>>(`/api/admin/users?${qs.toString()}`);
    },
  });

  const createMutation = useMutation({
    mutationFn: (body: CreateUserRequest) => apiClient.post<AuthUserDto>('/api/admin/users', body),
    onSuccess: (created) => {
      setCreatedBanner(`Created user "${created.username}" (${created.role}).`);
      setUsername('');
      setPassword('');
      setDisplayName('');
      setFormError(null);
      setFieldErrors({});
      void queryClient.invalidateQueries({ queryKey: ['admin-users'] });
    },
    onError: (err) => {
      setCreatedBanner(null);
      if (err instanceof ApiClientError) {
        setFormError(err.message);
        const mapped: Record<string, string> = {};
        for (const d of err.details) mapped[d.field] = d.issue;
        setFieldErrors(mapped);
      } else {
        setFormError('Unable to create user.');
      }
    },
  });

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    setFormError(null);
    setFieldErrors({});
    createMutation.mutate({
      username: username.trim(),
      password,
      displayName: displayName.trim(),
      role,
    });
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1 className="page-title">User Management</h1>
          <p className="page-subtitle">Browse accounts and provision admins, proctors, or candidates.</p>
        </div>
      </div>

      <div className="proctor-split">
        <section className="card">
          <div style={{ display: 'flex', gap: '0.6rem', flexWrap: 'wrap', marginBottom: '0.9rem' }}>
            <input
              type="search"
              aria-label="Search users"
              placeholder="Search username or display name..."
              className="input"
              style={{ flex: 1, minWidth: 180 }}
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
            <select
              aria-label="Filter users by role"
              className="select"
              style={{ width: 'auto' }}
              value={roleFilter}
              onChange={(e) => setRoleFilter(e.target.value)}
            >
              <option value="">All roles</option>
              <option value="ADMIN">ADMIN</option>
              <option value="PROCTOR">PROCTOR</option>
              <option value="CANDIDATE">CANDIDATE</option>
            </select>
          </div>

          {usersQuery.isLoading && <LoadingState message="Loading users..." />}
          {usersQuery.isError && (
            <ErrorState
              message={usersQuery.error instanceof Error ? usersQuery.error.message : 'Unable to load users.'}
              onRetry={() => void usersQuery.refetch()}
            />
          )}

          {usersQuery.data && usersQuery.data.items.length === 0 && (
            <EmptyState title="No matching users" />
          )}

          {usersQuery.data && usersQuery.data.items.length > 0 && (
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    <th>Display Name</th>
                    <th>Username</th>
                    <th>Role</th>
                  </tr>
                </thead>
                <tbody>
                  {usersQuery.data.items.map((u) => (
                    <tr key={u.id}>
                      <td><strong>{u.displayName}</strong></td>
                      <td>{u.username}</td>
                      <td><span className="pill">{u.role}</span></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>

        <section className="card">
          <h2 style={{ marginTop: 0, fontSize: '1.05rem' }}>Create User</h2>

          {createdBanner && <div className="alert alert-success">{createdBanner}</div>}
          {formError && (
            <div className="alert alert-error" role="alert">
              {formError}
            </div>
          )}

          <form onSubmit={handleSubmit}>
            <div className="field">
              <label htmlFor="user-username">Username</label>
              <input
                id="user-username"
                className="input"
                required
                value={username}
                onChange={(e) => setUsername(e.target.value)}
              />
              {fieldErrors.username && <span className="field-error">{fieldErrors.username}</span>}
            </div>

            <div className="field">
              <label htmlFor="user-display">Display name</label>
              <input
                id="user-display"
                className="input"
                required
                value={displayName}
                onChange={(e) => setDisplayName(e.target.value)}
              />
              {fieldErrors.displayName && <span className="field-error">{fieldErrors.displayName}</span>}
            </div>

            <div className="field">
              <label htmlFor="user-password">Password (min 8 chars)</label>
              <input
                id="user-password"
                type="password"
                className="input"
                minLength={8}
                required
                value={password}
                onChange={(e) => setPassword(e.target.value)}
              />
              {fieldErrors.password && <span className="field-error">{fieldErrors.password}</span>}
            </div>

            <div className="field">
              <label htmlFor="user-role">Role</label>
              <select
                id="user-role"
                className="select"
                value={role}
                onChange={(e) => setRole(e.target.value as Role)}
              >
                <option value="CANDIDATE">CANDIDATE</option>
                <option value="PROCTOR">PROCTOR</option>
                <option value="ADMIN">ADMIN</option>
              </select>
            </div>

            <button type="submit" className="btn btn-primary" disabled={createMutation.isPending}>
              <UserPlus size={15} aria-hidden="true" />
              <span>{createMutation.isPending ? 'Creating...' : 'Create User'}</span>
            </button>
          </form>
        </section>
      </div>
    </div>
  );
}
