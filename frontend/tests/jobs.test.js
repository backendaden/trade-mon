// @vitest-environment jsdom
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { checkSchedule, defaultAvailability, loadJobs, saveJob, addSampleJobs } from '../src/js/jobs';
import { scheduleServer } from './scheduleServer';

let server;
const job = { id: 1, contractorId: 7, customerId: 1, source: 'quote', version: 0 };
const values = { date: '2035-01-08', startTime: '09:00', endTime: '12:00', durationDays: 1 };
beforeEach(() => { localStorage.clear(); server = scheduleServer(); server.data().jobs = [{ ...job }]; });
afterEach(() => vi.unstubAllGlobals());

it('uses cookies, sends only scheduling fields, and never reads legacy jobs', async () => {
  localStorage.setItem('trademon-jobs-v1', JSON.stringify([{ id: 99 }]));
  expect((await loadJobs()).map(j => j.id)).toEqual([1]);
  const saved = await saveJob(job, { ...values, contractorId: 999, customerId: 999 });
  expect(saved.version).toBe(1);
  const call = server.calls.at(-1);
  expect(call.options.credentials).toBe('include');
  expect(call.options.headers['X-Requested-With']).toBe('TradeMon');
  expect(call.body).toEqual({ scheduledDate: values.date, startTime: '09:00', endTime: '12:00', durationDays: 1, version: 0 });
  expect(localStorage.getItem('trademon-jobs-v1')).toBe('[{"id":99}]');
});

it('loads saved schedules after logout, login, and clearing browser storage', async () => {
  await saveJob(job, values);
  server.userId = null;
  await expect(loadJobs()).rejects.toThrow('session has expired');
  localStorage.clear();
  server.userId = 8;
  expect(await loadJobs()).toEqual([]);
  server.userId = 7;
  expect((await loadJobs())[0].scheduledDate).toBe(values.date);
});

it.each([401, 403, 409, 500])('propagates HTTP %i without a local success fallback', async status => {
  server.fail = () => status;
  await expect(saveJob(job, values)).rejects.toHaveProperty('status', status);
  expect(server.data().jobs[0].version).toBe(0);
});

it('rejects malformed save responses and network failures', async () => {
  vi.stubGlobal('fetch', vi.fn(async () => ({ ok: true, status: 200, json: async () => ({}) })));
  await expect(saveJob(job, values)).rejects.toThrow('did not confirm');
  vi.stubGlobal('fetch', vi.fn(async () => { throw new TypeError('offline'); }));
  await expect(saveJob(job, values)).rejects.toThrow('Could not reach');
});

it('keeps samples out of real jobs and refuses to send them to the API', async () => {
  const samples = addSampleJobs({ id: 7, role: 'contractor' });
  expect(samples).toHaveLength(3);
  await expect(saveJob(samples[0], values)).rejects.toThrow('Demo jobs');
  expect(server.calls).toHaveLength(0);
  expect(await loadJobs()).toHaveLength(1);
});

it('previews actual overlapping hours, accepts touching boundaries and ignores the rescheduled job itself', () => {
  const other = { ...job, id: 2, scheduledDate: values.date, startTime: '12:00:00', endTime: '14:00:00', title: 'Other' };
  expect(checkSchedule(null, [other], job, values)).toEqual([]);
  expect(checkSchedule(null, [other], job, { ...values, endTime: '12:01' })[0]).toContain('Overlaps');
  expect(checkSchedule(null, [{ ...other, id: 1 }], job, { ...values, endTime: '13:00' })).toEqual([]);
  expect(checkSchedule(null, [other], job, { ...values, date: '2035-01-09' })).toEqual([]);
});

it('checks every day and both ends against availability, including vacations', () => {
  const availability = { ...defaultAvailability(), isSet: true, timeOff: ['2035-01-09'] };
  expect(checkSchedule(availability, [], job, { ...values, durationDays: 2 })[0]).toContain('day off');
  availability.timeOff = [];
  availability.days.tue.end = '11:00';
  expect(checkSchedule(availability, [], job, { ...values, durationDays: 2 })[0]).toContain('outside');
  expect(checkSchedule(availability, [], job, { ...values, startTime: '07:59' })[0]).toContain('outside');
});
