// @vitest-environment jsdom
import { afterEach, expect, it, vi } from 'vitest';
import { installDemoFallback } from '../src/js/demoServer';
import { loadJobs, loadAvailability } from '../src/js/jobs';

afterEach(() => { vi.unstubAllGlobals(); delete window.__trademonDemoInstalled; });

it('never substitutes demo data for real scheduling requests, and can retry the server', async () => {
  const real = vi.fn(async () => { throw new TypeError('offline'); });
  vi.stubGlobal('fetch', real);
  installDemoFallback();
  await expect(loadJobs()).rejects.toThrow('Could not reach');
  await expect(loadAvailability()).rejects.toThrow('Could not reach');
  expect(document.getElementById('demo-banner')).toBeNull();
  real.mockResolvedValue({ ok: true, status: 200, json: async () => [] });
  expect(await loadJobs()).toEqual([]);
  expect(real).toHaveBeenCalledTimes(4);
});
