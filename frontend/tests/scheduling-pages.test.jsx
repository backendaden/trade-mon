// @vitest-environment jsdom
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Link, MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import Availability from '../src/pages/Availability';
import Schedule from '../src/pages/Schedule';
import ScheduleJob from '../src/pages/ScheduleJob';
import Login from '../src/pages/Login';
import { todayISO } from '../src/js/jobs';
import { scheduleServer } from './scheduleServer';

const user = { id: 7, role: 'contractor', username: 'test' };
let server;
beforeEach(() => { window.localStorage.clear(); server = scheduleServer(); });
afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

it('cancels a scheduled job, retains the job, and permits scheduling it again', async () => {
  server.data().jobs = [job()];
  vi.spyOn(window, 'confirm').mockReturnValue(true);
  page('/schedule/new', user, { jobId: 1 });
  await userEvent.click(await screen.findByRole('button', { name: 'Cancel Scheduled Job' }));
  expect(window.confirm).toHaveBeenCalledWith('Cancel Scheduled Job? Only the schedule will be canceled. The project, accepted quote, and contract will be kept so you can schedule the job again.');
  expect(await screen.findByText('Schedule canceled. The project, accepted quote, and contract are unchanged. The job can be scheduled again.')).toBeTruthy();
  expect(server.data().jobs).toHaveLength(1);
  expect(server.data().jobs[0].scheduledDate).toBeNull();
  expect(screen.queryByRole('button', { name: 'Cancel Scheduled Job' })).toBeNull();
  fireEvent.change(screen.getByLabelText('Start date'), { target: { value: '2035-01-08' } });
  await userEvent.click(screen.getByRole('button', { name: 'Save schedule' }));
  expect(await screen.findByText('Job scheduled')).toBeTruthy();
  expect(server.data().jobs[0].version).toBe(3);
  window.confirm.mockRestore();
});

it('keeps a scheduled job visible when cancellation conflicts with another session', async () => {
  server.data().jobs = [job()];
  server.fail = call => call.path.endsWith('/cancel-schedule') ? 409 : null;
  vi.spyOn(window, 'confirm').mockReturnValue(true);
  page('/schedule/new', user, { jobId: 1 });
  await userEvent.click(await screen.findByRole('button', { name: 'Cancel Scheduled Job' }));
  expect(await screen.findByText('Server rejected this request.')).toBeTruthy();
  expect(server.data().jobs[0].scheduledDate).toBe(todayISO());
  expect(screen.getByRole('button', { name: 'Cancel Scheduled Job' })).toBeTruthy();
  window.confirm.mockRestore();
});

function Welcome() {
  const { state } = useLocation();
  return <Link to="/availability" state={state}>Open availability</Link>;
}

function page(path = '/availability', account = user, extra = {}) {
  return render(<MemoryRouter initialEntries={[{ pathname: path, state: { user: account, ...extra } }]}>
    <Routes>
      <Route path="/availability" element={<Availability />} />
      <Route path="/schedule" element={<Schedule />} />
      <Route path="/schedule/new" element={<ScheduleJob />} />
      <Route path="/login/:role" element={<Login />} />
      <Route path="/welcome" element={<Welcome />} />
      <Route path="/" element={<Link to="/login/contractor">Log in again</Link>} />
    </Routes>
  </MemoryRouter>);
}

function job(overrides = {}) {
  return { id: 1, version: 1, contractorId: 7, customerId: 1, customerUsername: 'Customer',
    title: 'Repair porch', status: 'scheduled', scheduledDate: todayISO(), startTime: '09:00', endTime: '12:00', endDate: todayISO(),
    durationDays: 1, history: [], ...overrides };
}

it.each(['hours', 'day off'])('shows every affected job and keeps edits after a %s conflict', async kind => {
  page();
  await screen.findByRole('button', { name: 'Save availability' });
  server.failureMessage = 'Cannot change availability. Conflicts with scheduled jobs: Kitchen (09:00–12:00); Bathroom (13:00–16:00). Existing schedules have not changed.';
  if (kind === 'hours') {
    fireEvent.change(document.getElementById('mon-start'), { target: { value: '10:00' } });
    server.fail = call => call.body?.dayOfWeek === 'mon' ? 409 : null;
  } else {
    fireEvent.change(screen.getByLabelText('Date'), { target: { value: '2035-01-08' } });
    await userEvent.click(screen.getByRole('button', { name: 'Add day off' }));
    server.fail = call => call.method === 'POST' && call.path.endsWith('/time-off') ? 409 : null;
  }
  await userEvent.click(screen.getByRole('button', { name: 'Save availability' }));
  expect(await screen.findByText(/Kitchen.*Bathroom/)).toBeTruthy();
  expect(screen.queryByText(/Availability saved/)).toBeNull();
  if (kind === 'hours') expect(document.getElementById('mon-start').value).toBe('10:00');
  else expect(screen.getByRole('button', { name: /Remove.*Jan 8/ })).toBeTruthy();
  expect(server.data().off).toEqual([]);
  // A corrected edit can be saved normally after a conflict.
  server.fail = null;
  if (kind === 'hours') fireEvent.change(document.getElementById('mon-start'), { target: { value: '08:00' } });
  else await userEvent.click(screen.getByRole('button', { name: /Remove.*Jan 8/ }));
  await userEvent.click(screen.getByRole('button', { name: 'Save availability' }));
  expect(await screen.findByText(/Availability saved/)).toBeTruthy();
});

it('shows loading and does not expose editable defaults before both requests finish', async () => {
  let release;
  server.pause = new Promise((resolve) => { release = resolve; });
  page();
  expect(screen.getByText('Loading availability...')).toBeTruthy();
  expect(screen.queryByRole('button', { name: 'Save availability' })).toBeNull();
  await act(async () => release());
  expect(await screen.findByRole('button', { name: 'Save availability' })).toBeTruthy();
});

it('shows load errors with retry, never substituting browser data', async () => {
  server.fail = () => 401;
  page();
  expect(await screen.findByText(/Your session has expired/)).toBeTruthy();
  expect(screen.queryByRole('checkbox')).toBeNull();
  server.fail = null;
  await userEvent.click(screen.getByRole('button', { name: 'Retry' }));
  expect(await screen.findByRole('checkbox', { name: 'Monday' })).toBeTruthy();
});

it('keeps edits on partial failure and successfully retries without duplicating records', async () => {
  page();
  const save = await screen.findByRole('button', { name: 'Save availability' });
  fireEvent.change(screen.getByLabelText('Date'), { target: { value: '2030-12-25' } });
  await userEvent.click(screen.getByRole('button', { name: 'Add day off' }));
  server.fail = (call) => call.body?.dayOfWeek === 'wed' ? 500 : null;
  await userEvent.click(save);
  expect(await screen.findByText(/Some changes may already have saved/)).toBeTruthy();
  expect(screen.getByRole('button', { name: /Remove.*Dec 25/ })).toBeTruthy();
  expect(server.data().slots).toHaveLength(2);
  server.fail = null;
  await userEvent.click(save);
  expect(await screen.findByText(/Availability saved/)).toBeTruthy();
  expect(server.data().slots).toHaveLength(7);
  expect(server.data().off).toEqual(['2030-12-25']);
});

it('disables editing and repeated submission while saving', async () => {
  page();
  const save = await screen.findByRole('button', { name: 'Save availability' });
  let release;
  server.pause = new Promise((resolve) => { release = resolve; });
  await userEvent.click(save);
  expect(screen.getByRole('button', { name: 'Saving...' }).closest('fieldset').disabled).toBe(true);
  await userEvent.click(screen.getByRole('button', { name: 'Saving...' }));
  await act(async () => release());
  await screen.findByText(/Availability saved/);
  expect(server.calls.filter((call) => call.method === 'POST' && call.path.endsWith('/availability'))).toHaveLength(7);
});

it('validates working hours, duplicate days off, and past dates before writing', async () => {
  page();
  const save = await screen.findByRole('button', { name: 'Save availability' });
  fireEvent.change(document.getElementById('mon-end'), { target: { value: '07:00' } });
  await userEvent.click(save);
  expect(screen.getByText('Monday must end after it starts.')).toBeTruthy();
  fireEvent.change(screen.getByLabelText('Date'), { target: { value: '2000-01-01' } });
  await userEvent.click(screen.getByRole('button', { name: 'Add day off' }));
  expect(screen.getByText(/That date has already passed/)).toBeTruthy();
  fireEvent.change(screen.getByLabelText('Date'), { target: { value: '2030-12-25' } });
  await userEvent.click(screen.getByRole('button', { name: 'Add day off' }));
  fireEvent.change(screen.getByLabelText('Date'), { target: { value: '2030-12-25' } });
  await userEvent.click(screen.getByRole('button', { name: 'Add day off' }));
  expect(screen.getByText(/already marked as a day off/)).toBeTruthy();
  expect(server.calls.every((call) => call.method === 'GET')).toBe(true);
});

it('removes a persisted day off on Save and reloads it correctly', async () => {
  server.data().off = ['2030-12-25'];
  const view = page();
  await userEvent.click(await screen.findByRole('button', { name: /Remove.*Dec 25/ }));
  await userEvent.click(screen.getByRole('button', { name: 'Save availability' }));
  await screen.findByText(/Availability saved/);
  expect(server.data().off).toEqual([]);
  view.unmount();
  page();
  await screen.findByRole('button', { name: 'Save availability' });
  expect(screen.getByText('No days off added.')).toBeTruthy();
});

it('survives the existing logout and login UI flow without localStorage availability', async () => {
  page();
  await screen.findByRole('button', { name: 'Save availability' });
  fireEvent.change(document.getElementById('mon-start'), { target: { value: '10:00' } });
  fireEvent.change(screen.getByLabelText('Date'), { target: { value: '2030-12-25' } });
  await userEvent.click(screen.getByRole('button', { name: 'Add day off' }));
  await userEvent.click(screen.getByRole('button', { name: 'Save availability' }));
  await screen.findByText(/Availability saved/);
  await userEvent.click(screen.getByRole('button', { name: /Log out/i }));
  await userEvent.click(await screen.findByRole('link', { name: 'Log in again' }));
  await userEvent.type(screen.getByLabelText('Username or email'), 'test');
  await userEvent.type(screen.getByLabelText('Password'), 'testpass');
  await userEvent.click(screen.getByRole('button', { name: 'Log in' }));
  await userEvent.click(await screen.findByRole('link', { name: 'Open availability' }));
  await screen.findByRole('button', { name: 'Save availability' });
  expect(document.getElementById('mon-start').value).toBe('10:00');
  expect(screen.getByRole('button', { name: /Remove.*Dec 25/ })).toBeTruthy();
  expect(window.localStorage.getItem('trademon-availability-7')).toBeNull();
});

it('shows API days off on the existing calendar and preserves job listings', async () => {
  server.data().jobs = [job()];
  server.data().off = [todayISO()];
  page('/schedule');
  await screen.findByText(/Repair porch/);
  await waitFor(() => expect(document.querySelector('.cal-day.is-today').classList.contains('is-off')).toBe(true));
  await userEvent.click(screen.getByRole('button', { name: 'List' }));
  expect(screen.getByRole('heading', { name: 'Repair porch' })).toBeTruthy();
});

it('shows a calendar error and can retry without hiding existing jobs', async () => {
  server.data().jobs = [job()];
  server.fail = call => call.path.includes('contractor-schedule') ? 500 : null;
  page('/schedule');
  await screen.findByText(/Days off cannot be shown/);
  expect(await screen.findByText(/Repair porch/)).toBeTruthy();
  server.fail = null;
  await userEvent.click(screen.getByRole('button', { name: 'Retry availability' }));
  await waitFor(() => expect(screen.queryByText(/Days off cannot be shown/)).toBeNull());
});

it('shows conflicts from the backend and never reports success', async () => {
  server.data().jobs = [job(), job({ id: 2, title: 'Other job' })];
  server.fail = call => call.method === 'PUT' ? 409 : null;
  page('/schedule/new', user, { jobId: 1 });
  await screen.findByRole('option', { name: /Repair porch/ });
  expect(screen.getByLabelText('Daily end time').value).toBe('12:00');
  await userEvent.click(screen.getByRole('button', { name: 'Save schedule' }));
  expect(await screen.findByText('Server rejected this request.')).toBeTruthy();
  expect(screen.queryByRole('heading', { name: 'Job scheduled' })).toBeNull();
  expect(server.data().jobs[0].version).toBe(1);
});

it('waits for server confirmation, prevents repeat clicks, and shows the saved times', async () => {
  server.data().jobs = [job()];
  page('/schedule/new', user, { jobId: 1 });
  await screen.findByRole('option', { name: /Repair porch/ });
  fireEvent.change(screen.getByLabelText('Daily end time'), { target: { value: '14:00' } });
  let release;
  server.pause = new Promise(resolve => { release = resolve; });
  await userEvent.click(screen.getByRole('button', { name: 'Save schedule' }));
  expect(screen.queryByRole('heading', { name: 'Job scheduled' })).toBeNull();
  expect(screen.getByRole('button', { name: 'Saving...' }).closest('fieldset').disabled).toBe(true);
  await userEvent.click(screen.getByRole('button', { name: 'Saving...' }));
  await act(async () => release());
  expect(await screen.findByRole('heading', { name: 'Job scheduled' })).toBeTruthy();
  expect(screen.getByText(/Daily 9:00 AM–2:00 PM/)).toBeTruthy();
  expect(server.calls.filter(call => call.method === 'PUT')).toHaveLength(1);
  expect(window.localStorage.getItem('trademon-jobs-v1')).toBeNull();
});

it.each([401, 500, new TypeError('offline')])('keeps form values on save failure %s', async failure => {
  server.data().jobs = [job()];
  page('/schedule/new', user, { jobId: 1 });
  await screen.findByRole('option', { name: /Repair porch/ });
  server.fail = call => call.method === 'PUT' ? failure : null;
  fireEvent.change(screen.getByLabelText('Daily end time'), { target: { value: '15:00' } });
  await userEvent.click(screen.getByRole('button', { name: 'Save schedule' }));
  await waitFor(() => expect(document.querySelector('.form-error')).toBeTruthy());
  expect(screen.getByLabelText('Daily end time').value).toBe('15:00');
  expect(screen.queryByRole('heading', { name: 'Job scheduled' })).toBeNull();
});

it('reloads persisted jobs after remount, ignoring legacy localStorage', async () => {
  server.data().jobs = [job()];
  window.localStorage.setItem('trademon-jobs-v1', JSON.stringify([job({ title: 'Stale browser job' })]));
  const view = page('/schedule');
  await screen.findByText(/Repair porch/);
  expect(screen.queryByText('Stale browser job')).toBeNull();
  view.unmount();
  window.localStorage.clear();
  page('/schedule');
  expect(await screen.findByText(/Repair porch/)).toBeTruthy();
});

it('keeps demo preview separate from customer projects and cannot save demo jobs', async () => {
  server.data().jobs = [job()];
  page('/schedule');
  await screen.findByText(/Repair porch/);
  await userEvent.click(screen.getByRole('button', { name: 'Preview sample jobs' }));
  expect(screen.getByText(/Demo preview only/)).toBeTruthy();
  expect(screen.queryByText(/Repair porch/)).toBeNull();
  await userEvent.click(screen.getByRole('button', { name: 'List' }));
  expect(screen.queryByRole('link', { name: 'Reschedule' })).toBeNull();
  await userEvent.click(screen.getByRole('button', { name: 'Show my projects' }));
  expect(await screen.findByRole('heading', { name: 'Repair porch' })).toBeTruthy();
  expect(server.calls.every(call => call.method === 'GET')).toBe(true);
});

it('validates the end time before calling the API', async () => {
  server.data().jobs = [job()];
  page('/schedule/new', user, { jobId: 1 });
  await screen.findByRole('option', { name: /Repair porch/ });
  fireEvent.change(screen.getByLabelText('Daily end time'), { target: { value: '08:00' } });
  await userEvent.click(screen.getByRole('button', { name: 'Save schedule' }));
  expect(screen.getByText('Daily end time must be later than the start time.')).toBeTruthy();
  expect(server.calls.every(call => call.method === 'GET')).toBe(true);
});

it('does not request contractor availability for customers', async () => {
  page('/schedule', { id: 1, role: 'customer' });
  await screen.findByText('Nothing scheduled yet');
  expect(server.calls.some((call) => call.path.includes('contractor-schedule'))).toBe(false);
  expect(server.calls.some(call => call.path === '/api/scheduled-jobs')).toBe(true);
});
