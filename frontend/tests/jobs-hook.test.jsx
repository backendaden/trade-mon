// @vitest-environment jsdom
import { act, cleanup, renderHook, waitFor } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import useScheduledJobs from '../src/hooks/useScheduledJobs';

afterEach(() => { cleanup(); vi.unstubAllGlobals(); });
it('hides old account jobs immediately and ignores late responses', async () => {
  const pending = [];
  vi.stubGlobal('fetch', vi.fn((url, options) => new Promise(resolve => pending.push({ options, resolve }))));
  const { result, rerender } = renderHook(({ id }) => useScheduledJobs({ id }), { initialProps: { id: 7 } });
  rerender({ id: 8 });
  expect(pending[0].options.signal.aborted).toBe(true);
  expect(result.current.jobs).toEqual([]);
  await act(async () => pending[1].resolve({ ok: true, status: 200, json: async () => [{ id: 8 }] }));
  await waitFor(() => expect(result.current.jobs[0].id).toBe(8));
  await act(async () => pending[0].resolve({ ok: true, status: 200, json: async () => [{ id: 7 }] }));
  expect(result.current.jobs[0].id).toBe(8);
});
