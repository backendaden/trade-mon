// @vitest-environment jsdom
import { act, cleanup, renderHook, waitFor } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import useContractorAvailability from '../src/hooks/useContractorAvailability';

afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

it('aborts old-account requests and ignores late results after the account changes', async () => {
  const pending = [];
  vi.stubGlobal('fetch', vi.fn((url, options) => new Promise((resolve) => pending.push({ url, options, resolve }))));
  const { result, rerender } = renderHook(({ id }) => useContractorAvailability({ id, role: 'contractor' }),
    { initialProps: { id: 7 } });
  expect(pending).toHaveLength(2);
  rerender({ id: 8 });
  expect(pending[0].options.signal.aborted).toBe(true);
  expect(result.current.availability).toBeNull();
  await act(async () => {
    pending[2].resolve({ ok: true, status: 200, json: async () => [] });
    pending[3].resolve({ ok: true, status: 200, json: async () => [{ offDate: '2030-01-08' }] });
  });
  await waitFor(() => expect(result.current.availability.timeOff).toEqual(['2030-01-08']));
  await act(async () => {
    pending[0].resolve({ ok: true, status: 200, json: async () => [] });
    pending[1].resolve({ ok: true, status: 200, json: async () => [{ offDate: '2030-01-07' }] });
  });
  expect(result.current.availability.timeOff).toEqual(['2030-01-08']);
});
