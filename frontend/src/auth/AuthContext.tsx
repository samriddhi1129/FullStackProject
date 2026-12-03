import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { apiClient, onUnauthorized } from '../api/client';
import { AuthUserSchema } from '../api/schemas';
import type { AuthUserDto, Role } from '../api/types';

interface AuthContextValue {
  user: AuthUserDto | null;
  loading: boolean;
  login: (username: string, password: string) => Promise<AuthUserDto>;
  logout: () => Promise<void>;
  refreshUser: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function defaultRouteForRole(role: Role): string {
  switch (role) {
    case 'ADMIN':
      return '/admin/exams';
    case 'PROCTOR':
      return '/proctor/exams';
    case 'CANDIDATE':
      return '/candidate/exams';
  }
}

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<AuthUserDto | null>(null);
  const [loading, setLoading] = useState(true);

  const refreshUser = useCallback(async () => {
    try {
      const me = await apiClient.get('/api/auth/me', {
        schema: AuthUserSchema,
        skipAuthRedirect: true,
      });
      setUser(me);
    } catch {
      setUser(null);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void refreshUser();
  }, [refreshUser]);

  useEffect(() => {
    return onUnauthorized(() => {
      setUser(null);
    });
  }, []);

  const login = useCallback(async (username: string, password: string) => {
    const loggedIn = await apiClient.post<AuthUserDto>(
      '/api/auth/login',
      { username, password },
      { schema: AuthUserSchema, skipAuthRedirect: true },
    );
    setUser(loggedIn);
    return loggedIn;
  }, []);

  const logout = useCallback(async () => {
    try {
      await apiClient.post('/api/auth/logout', undefined, { skipAuthRedirect: true });
    } finally {
      setUser(null);
    }
  }, []);

  return (
    <AuthContext.Provider value={{ user, loading, login, logout, refreshUser }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return ctx;
}
