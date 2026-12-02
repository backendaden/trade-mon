import { API_BASE } from './api';
/** Real jobs and availability use the authenticated API. Demo jobs are in-memory only. */
const SCHEDULE_API = `${API_BASE}/api/contractor-schedule`;
const JOB_API = `${API_BASE}/api/scheduled-jobs`;

/* ------------------------------------------------------------------ */
/* Statuses                                                            */
/* ------------------------------------------------------------------ */

export const STATUSES = [
  { value: 'scheduled', label: 'Scheduled', step: 0 },
  { value: 'in_progress', label: 'In progress', step: 1 },
  { value: 'on_hold', label: 'On hold', step: 1 },
  { value: 'completed', label: 'Completed', step: 2 },
];

export const STEPS = ['Scheduled', 'In progress', 'Completed'];

export const statusInfo = (value) => STATUSES.find((status) => status.value === value) || STATUSES[0];

export const WEEK = [
  { key: 'mon', label: 'Monday' },
  { key: 'tue', label: 'Tuesday' },
  { key: 'wed', label: 'Wednesday' },
  { key: 'thu', label: 'Thursday' },
  { key: 'fri', label: 'Friday' },
  { key: 'sat', label: 'Saturday' },
  { key: 'sun', label: 'Sunday' },
];

const KEY_BY_WEEKDAY = ['sun', 'mon', 'tue', 'wed', 'thu', 'fri', 'sat'];

/* ------------------------------------------------------------------ */
/* Dates (plain YYYY-MM-DD strings, always read as local dates)        */
/* ------------------------------------------------------------------ */

const pad = (number) => String(number).padStart(2, '0');

export const toISO = (date) => `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;

export function parseISO(iso) {
  const [year, month, day] = String(iso).split('-').map(Number);
  return new Date(year, month - 1, day);
}

export const todayISO = () => toISO(new Date());

export function addDays(iso, count) {
  const date = parseISO(iso);
  date.setDate(date.getDate() + count);
  return toISO(date);
}

export function isValidISO(iso) {
  return /^\d{4}-\d{2}-\d{2}$/.test(String(iso)) && toISO(parseISO(iso)) === iso;
}

export function formatDate(iso, options) {
  return parseISO(iso).toLocaleDateString(
    'en-US',
    options || { weekday: 'short', month: 'short', day: 'numeric', year: 'numeric' },
  );
}

export function formatTime(hhmm) {
  if (!hhmm) return '';
  const [hours, minutes] = hhmm.split(':').map(Number);
  return `${hours % 12 || 12}:${pad(minutes)} ${hours >= 12 ? 'PM' : 'AM'}`;
}

export function formatStamp(timestamp) {
  return new Date(timestamp).toLocaleString('en-US', {
    month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit',
  });
}

/** Weeks (Sunday first) of day cells for one month, for the calendar grid. */
export function monthMatrix(year, month) {
  const start = new Date(year, month, 1 - new Date(year, month, 1).getDay());
  const weeks = [];

  for (let week = 0; week < 6; week += 1) {
    const cells = [];
    for (let day = 0; day < 7; day += 1) {
      const date = new Date(start.getFullYear(), start.getMonth(), start.getDate() + week * 7 + day);
      cells.push({ iso: toISO(date), day: date.getDate(), inMonth: date.getMonth() === month });
    }
    weeks.push(cells);
  }

  return weeks.filter((cells, index) => index < 5 || cells.some((cell) => cell.inMonth));
}

/** Every calendar day a scheduled job covers. */
export function jobDates(job) {
  if (!job.scheduledDate) return [];
  return Array.from({ length: job.durationDays || 1 }, (_, index) => addDays(job.scheduledDate, index));
}

/* ------------------------------------------------------------------ */
/* Availability                                                        */
/* ------------------------------------------------------------------ */

export function defaultAvailability() {
  const days = {};
  WEEK.forEach(({ key }, index) => {
    days[key] = { on: index < 5, start: '08:00', end: '17:00' };
  });
  return { days, timeOff: [], isSet: false };
}

async function scheduleRequest(path, { method = 'GET', body, signal } = {}, base = SCHEDULE_API) {
  let response;
  try {
    response = await fetch(`${base}${path}`, {
      method, credentials: 'include', signal,
      headers: { 'X-Requested-With': 'TradeMon', ...(body ? { 'Content-Type': 'application/json' } : {}) },
      ...(body ? { body: JSON.stringify(body) } : {}),
    });
  } catch (error) {
    if (error.name === 'AbortError') throw error;
    throw new Error('Could not reach the server. Check your connection and try again.', { cause: error });
  }
  if (!response.ok) {
    const body = await response.json().catch(() => ({}));
    const message = response.status === 401 ? 'Your session has expired. Log in again to access your schedule.'
      : body.message || 'Could not load or save your schedule. Please try again.';
    const error = new Error(message);
    error.status = response.status;
    throw error;
  }
  return response.status === 204 ? null : response.json();
}

/** No identity parameter: the backend uses the existing login session cookie. */
export async function loadAvailability({ signal } = {}) {
  const [slots, daysOff] = await Promise.all([
    scheduleRequest('/availability', { signal }),
    scheduleRequest('/time-off', { signal }),
  ]);
  if (!Array.isArray(slots) || !Array.isArray(daysOff)) throw new Error('The server returned invalid availability data.');
  const result = defaultAvailability();
  // With a partially saved week, missing rows are unset, not assumed working.
  if (slots.length) WEEK.forEach(({ key }) => { result.days[key].on = false; });
  for (const slot of slots) {
    if (!result.days[slot.dayOfWeek]) throw new Error('The server returned an invalid weekday.');
    result.days[slot.dayOfWeek] = {
      on: slot.isAvailable,
      // Keep seconds/fractions when present, but normalize whole minutes for the existing time inputs.
      start: slot.startTime?.replace(/^(\d{2}:\d{2}):00$/, '$1') || '08:00',
      end: slot.endTime?.replace(/^(\d{2}:\d{2}):00$/, '$1') || '17:00',
    };
  }
  result.timeOff = daysOff.map((day) => day.offDate).sort();
  result.isSet = slots.length > 0;
  result.storedDays = slots.map((slot) => slot.dayOfWeek);
  return result;
}

const sameHours = (a, b) => a.on === b.on && (!a.on || (a.start === b.start && a.end === b.end));

/**
 * The API saves individual records, not a whole-week transaction. Re-read before
 * each attempt so a retry after partial success converges without duplicates.
 * Compare with the original draft baseline to avoid deleting another tab's days off.
 */
export async function saveAvailability(availability, original) {
  const current = await loadAvailability();
  for (const { key } of WEEK) {
    const desired = availability.days[key];
    const changed = !original.storedDays?.includes(key) || !sameHours(desired, original.days[key]);
    if (!changed || (current.storedDays.includes(key) && sameHours(desired, current.days[key]))) continue;
    const exists = current.storedDays.includes(key);
    await scheduleRequest(exists ? `/availability/${key}` : '/availability', {
      method: exists ? 'PUT' : 'POST',
      body: { dayOfWeek: key, isAvailable: desired.on,
        startTime: desired.on ? desired.start : null, endTime: desired.on ? desired.end : null },
    });
  }
  for (const offDate of availability.timeOff) {
    if (original.timeOff.includes(offDate) || current.timeOff.includes(offDate)) continue;
    try {
      await scheduleRequest('/time-off', { method: 'POST', body: { offDate } });
    } catch (error) {
      if (error.status !== 409) throw error;
      // 409 can now mean a scheduled-job conflict, not just a duplicate day off.
      // Only accept a duplicate retry after confirming that the date really exists.
      const latest = await loadAvailability().catch(() => null);
      if (!latest?.timeOff.includes(offDate)) throw error;
    }
  }
  for (const offDate of original.timeOff) {
    if (availability.timeOff.includes(offDate) || !current.timeOff.includes(offDate)) continue;
    try {
      await scheduleRequest(`/time-off/${offDate}`, { method: 'DELETE' });
    } catch (error) {
      if (error.status !== 404) throw error; // Already removed.
    }
  }
  return loadAvailability();
}

/** "Mon-Fri 8:00 AM-5:00 PM" style text for the days that are on. */
export function availabilitySummary(availability) {
  const short = (index) => WEEK[index].label.slice(0, 3);
  const runs = [];

  WEEK.forEach(({ key }, index) => {
    const day = availability.days[key];
    if (!day.on) return;
    const last = runs[runs.length - 1];
    if (last && last.end === index - 1 && last.start === day.start && last.close === day.end) {
      last.end = index;
    } else {
      runs.push({ first: index, end: index, start: day.start, close: day.end });
    }
  });

  if (runs.length === 0) return 'No days set';

  return runs
    .map((run) => {
      const days = run.first === run.end ? short(run.first) : `${short(run.first)}-${short(run.end)}`;
      return `${days} ${formatTime(run.start)}-${formatTime(run.close)}`;
    })
    .join('; ');
}

/* ------------------------------------------------------------------ */
/* Jobs                                                                */
/* ------------------------------------------------------------------ */

export async function loadJobs({ signal } = {}) {
  const data = await scheduleRequest('', { signal }, JOB_API);
  if (!Array.isArray(data) || data.some(job => !Number.isSafeInteger(job.id))) {
    throw new Error('The server returned invalid jobs. Please retry.');
  }
  return data.map(job => ({ ...job, source: 'quote', sourceQuoteId: job.id }));
}

export async function cancelScheduledJob(job) {
  if (job.source === 'sample' || !Number.isSafeInteger(job.id)) throw new Error('Demo scheduled jobs cannot be canceled.');
  const saved = await scheduleRequest(`/${job.id}/cancel-schedule`, { method: 'POST', body: { version: job.version } }, JOB_API);
  if (saved?.id !== job.id || saved.scheduledDate != null || !(saved.version > job.version)) {
    throw new Error('The server did not confirm cancellation. Reload jobs before retrying.');
  }
  return { ...saved, source: 'quote', sourceQuoteId: saved.id };
}

export async function saveJob(job, values) {
  if (job.source === 'sample' || !Number.isSafeInteger(job.id)) throw new Error('Demo jobs cannot be saved as customer projects.');
  // Deliberately whitelist fields. Ownership and status come from the server.
  const body = { scheduledDate: values.date, startTime: values.startTime, endTime: values.endTime,
    durationDays: Number(values.durationDays), version: job.version };
  const saved = await scheduleRequest(`/${job.id}`, { method: 'PUT', body }, JOB_API);
  if (saved?.id !== job.id || !saved.scheduledDate || !saved.endTime || !(saved.version > 0)) {
    throw new Error('The server did not confirm the saved schedule. Reload jobs to check before retrying.');
  }
  return { ...saved, source: 'quote', sourceQuoteId: saved.id };
}

/** Preview only: the transaction on the server always performs the final checks. */
export function checkSchedule(availability, jobs, job, { date, startTime, endTime, durationDays }) {
  const warnings = [];
  const seconds = time => {
    const [h, m, s = 0] = String(time).split(':').map(Number);
    return h * 3600 + m * 60 + s;
  };
  const days = Array.from({ length: durationDays || 1 }, (_, index) => addDays(date, index));
  if (availability && !availability.isSet) warnings.push('Save your weekly availability before scheduling.');
  days.forEach(iso => {
    if (!availability) return;
    const weekday = WEEK.find(({ key }) => key === KEY_BY_WEEKDAY[parseISO(iso).getDay()]);
    const hours = availability.days[weekday.key];
    if (availability.timeOff.includes(iso)) warnings.push(`${formatDate(iso)} is marked as a day off.`);
    else if (!hours.on) warnings.push(`${formatDate(iso)} is not one of your working days.`);
    else if (startTime && endTime && (seconds(startTime) < seconds(hours.start) || seconds(endTime) > seconds(hours.end))) {
      warnings.push(`${formatDate(iso)} is outside your working hours (${formatTime(hours.start)}–${formatTime(hours.end)}).`);
    }
  });
  jobs.filter(other => other.contractorId === job.contractorId && other.id !== job.id && other.scheduledDate)
    .forEach(other => {
      if (days.some(iso => jobDates(other).includes(iso)) && seconds(startTime) < seconds(other.endTime) && seconds(endTime) > seconds(other.startTime)) {
        warnings.push(`Overlaps with "${other.title}" for ${other.customerUsername}.`);
      }
    });
  return warnings;
}

/* ------------------------------------------------------------------ */
/* Sample jobs (for demos with no accepted quotes yet)                 */
/* ------------------------------------------------------------------ */

const SAMPLE_TITLES = {
  'General Carpentry': ['Build deck stairs', 'Install interior trim', 'Repair porch railing'],
  Electrical: ['Rewire kitchen outlets', 'Install ceiling fan', 'Replace breaker panel'],
  Plumbing: ['Replace kitchen faucet', 'Fix leaking water heater', 'Install bathroom sink'],
  HVAC: ['Furnace tune-up', 'Install smart thermostat', 'Replace air filter housing'],
  'Tiling/Flooring': ['Retile bathroom floor', 'Install kitchen backsplash', 'Lay laminate flooring'],
};

const SAMPLE_PLAN = [
  { offset: -9, days: 2, status: 'completed', notes: ['Job scheduled', 'Work started', 'All finished and cleaned up'] },
  { offset: -1, days: 3, status: 'in_progress', notes: ['Job scheduled', 'Work started, first day done'] },
  { offset: 5, days: 1, status: 'scheduled', notes: ['Job scheduled'] },
];

export function addSampleJobs(user) {
  const isContractor = user.role === 'contractor';
  const today = todayISO();
  const trade = user.trade || 'Electrical';

  const partners = isContractor
    ? [1, 2, 3].map(() => ({ id: 1, username: 'demo_customer', trade }))
    : [
      { id: 2, username: 'janedoe', trade: 'Electrical' },
      { id: 4, username: 'pete_plumbing', trade: 'Plumbing' },
      { id: 6, username: 'tile_tom', trade: 'Tiling/Flooring' },
    ];

  const jobs = [];

  SAMPLE_PLAN.forEach((plan, index) => {
    const partner = partners[index];
    const date = addDays(today, plan.offset);
    const statuses = ['scheduled', 'in_progress', 'completed'];

    jobs.push({
      id: `demo-${index}`,
      source: 'sample',
      title: (SAMPLE_TITLES[partner.trade] || SAMPLE_TITLES.Electrical)[index],
      trade: partner.trade,
      customerId: isContractor ? partner.id : user.id,
      customerUsername: isContractor ? partner.username : user.username,
      contractorId: isContractor ? user.id : partner.id,
      contractorUsername: isContractor ? user.username : partner.username,
      location: user.serviceArea || '16057',
      scheduledDate: date,
      startTime: '09:00',
      endTime: '12:00',
      durationDays: plan.days,
      status: plan.status,
      history: plan.notes.map((note, step) => ({
        at: new Date(`${addDays(date, step)}T09:00:00`).toISOString(),
        status: statuses[Math.min(step, statuses.indexOf(plan.status))],
        note,
      })),
    });
  });

  return jobs;
}
