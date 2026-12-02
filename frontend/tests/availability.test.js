// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { defaultAvailability, loadAvailability, saveAvailability } from '../src/js/jobs';
import { scheduleServer } from './scheduleServer';

let server;
beforeEach(() => { window.localStorage.clear(); server = scheduleServer(); });
afterEach(() => vi.unstubAllGlobals());

it('does not swallow a day-off scheduling conflict or report a save', async () => {
  const original = await loadAvailability();
  server.fail = call => call.method === 'POST' && call.path.endsWith('/time-off') ? 409 : null;
  server.failureMessage = 'Conflicts with scheduled jobs: Kitchen; Bathroom.';
  await expect(saveAvailability({ ...original, timeOff: ['2035-01-08'] }, original))
    .rejects.toThrow('Kitchen; Bathroom');
  expect(server.data().off).toEqual([]);
});

it('still accepts an actual duplicate day-off created by another session', async () => {
  const original = await loadAvailability();
  server.fail = call => {
    if (call.method === 'POST' && call.path.endsWith('/time-off')) {
      server.data().off.push('2035-01-08');
      return 409;
    }
    return null;
  };
  const saved = await saveAvailability({ ...original, timeOff: ['2035-01-08'] }, original);
  expect(saved.timeOff).toEqual(['2035-01-08']);
});

describe('availability API', () => {
  it('loads both resources using cookies, without a client-supplied identity or localStorage', async () => {
    window.localStorage.setItem('trademon-availability-7', JSON.stringify({ timeOff: ['2099-01-01'] }));
    server.data().slots = [{ dayOfWeek: 'mon', isAvailable: true, startTime: '09:00:00', endTime: '17:00:00' }];
    server.data().off = ['2030-02-02', '2030-01-01'];
    const loaded = await loadAvailability();
    expect(loaded.days.mon).toEqual({ on: true, start: '09:00', end: '17:00' });
    expect(loaded.days.tue.on).toBe(false);
    expect(loaded.timeOff).toEqual(['2030-01-01', '2030-02-02']);
    expect(loaded.isSet).toBe(true);
    for (const call of server.calls) {
      expect(call.options.credentials).toBe('include');
      expect(call.options.headers['X-Requested-With']).toBe('TradeMon');
      expect(call.body).toBeNull();
      expect(call.path).not.toContain('?');
    }
  });

  it('keeps the weekday preset for a new account without treating it as saved', async () => {
    const loaded = await loadAvailability();
    expect(loaded.days).toEqual(defaultAvailability().days);
    expect(loaded.isSet).toBe(false);
    expect(server.calls.every((call) => call.method === 'GET')).toBe(true);
  });

  it('creates seven unique slots and days off, then updates and deletes via the API', async () => {
    const original = await loadAvailability();
    const draft = structuredClone(original);
    draft.timeOff = ['2030-01-01'];
    const saved = await saveAvailability(draft, original);
    expect(saved.storedDays).toHaveLength(7);
    expect(server.data().off).toEqual(['2030-01-01']);
    expect(window.localStorage.length).toBe(0);
    const edited = structuredClone(saved);
    edited.days.mon.start = '10:00';
    edited.timeOff = ['2030-01-02'];
    server.calls.length = 0;
    await saveAvailability(edited, saved);
    const writes = server.calls.filter((call) => call.method !== 'GET');
    expect(writes.map((call) => call.method)).toEqual(['PUT', 'POST', 'DELETE']);
    expect(writes[0].path).toMatch(/\/availability\/mon$/);
    expect(writes[0].body).toEqual({ dayOfWeek: 'mon', isAvailable: true, startTime: '10:00', endTime: '17:00' });
    expect(server.data().off).toEqual(['2030-01-02']);
    expect(server.data().slots.find((slot) => slot.dayOfWeek === 'sat').startTime).toBeNull();
  });

  it('recovers from partial saves on retry without duplicates', async () => {
    const original = await loadAvailability();
    const draft = { ...original, timeOff: ['2030-01-01'] };
    server.fail = (call) => call.body?.dayOfWeek === 'wed' ? 500 : null;
    await expect(saveAvailability(draft, original)).rejects.toThrow('Server rejected');
    expect(server.data().slots).toHaveLength(2);
    server.fail = null;
    await saveAvailability(draft, original);
    expect(server.data().slots).toHaveLength(7);
    expect(server.data().off).toEqual(['2030-01-01']);
  });

  it('preserves unrelated changes made in another tab', async () => {
    const original = await saveAvailability(defaultAvailability(), defaultAvailability());
    server.data().off.push('2030-02-01');
    server.data().slots.find((slot) => slot.dayOfWeek === 'tue').startTime = '11:00';
    const draft = structuredClone(original);
    draft.days.mon.start = '10:00';
    const saved = await saveAvailability(draft, original);
    expect(saved.timeOff).toEqual(['2030-02-01']);
    expect(saved.days.tue.start).toBe('11:00');
  });

  it.each([401, 403, 500])('rejects HTTP %i instead of falling back to defaults', async (status) => {
    server.fail = () => status;
    await expect(loadAvailability()).rejects.toThrow(status === 401 ? 'session has expired' : 'Server rejected');
  });

  it('rejects network failures and propagates cancellation', async () => {
    server.fail = () => new TypeError('Network error');
    await expect(loadAvailability()).rejects.toThrow('Could not reach');
    server.fail = () => new DOMException('Aborted', 'AbortError');
    await expect(loadAvailability()).rejects.toHaveProperty('name', 'AbortError');
  });

  it('preserves saved availability across logout/login and separates accounts', async () => {
    const original = await loadAvailability();
    await saveAvailability({ ...original, timeOff: ['2030-01-01'] }, original);
    server.userId = null;
    await expect(loadAvailability()).rejects.toThrow('session has expired');
    window.localStorage.clear();
    server.userId = 8;
    expect((await loadAvailability()).timeOff).toEqual([]);
    server.userId = 7;
    expect((await loadAvailability()).timeOff).toEqual(['2030-01-01']);
  });
});

