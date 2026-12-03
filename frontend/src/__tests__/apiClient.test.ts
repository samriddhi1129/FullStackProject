import { describe, expect, it, vi } from 'vitest';
import { apiClient, ApiClientError, onUnauthorized } from '../api/client';
import { mockDb } from '../mocks/db';

describe('apiClient (M1)', () => {
  it('triggers onUnauthorized callback on 401 responses', async () => {
    const listener = vi.fn();
    const unsub = onUnauthorized(listener);
    await expect(apiClient.get('/api/auth/me')).rejects.toBeInstanceOf(ApiClientError);
    expect(listener).toHaveBeenCalledTimes(1);
    unsub();
  });

  it('returns parsed payload for authenticated requests and 403 for wrong role', async () => {
    mockDb.currentUserId = mockDb.users.find((u) => u.username === 'candidate1')!.id;
    const exams = await apiClient.get<{ items: unknown[] }>('/api/exams');
    expect(exams.items.length).toBeGreaterThan(0);

    await expect(apiClient.get('/api/admin/users')).rejects.toMatchObject({
      status: 403,
      code: 'FORBIDDEN',
    });
  });
});
