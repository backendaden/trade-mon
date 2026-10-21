/**
 * Scheduling and job status data.
 *
 * The backend has no jobs or availability tables yet, so this file keeps them
 * in this browser (localStorage) and works the same with the backend on or off.
 * When the backend is on, accepted quotes become jobs automatically.
 */

const JOBS_KEY = 'trademon-jobs-v1';
const availabilityKey = (contractorId) => `trademon-availability-${contractorId}`;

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
/* Storage                                                             */
/* ------------------------------------------------------------------ */

function readJson(key, fallback) {
  try {
    const raw = window.localStorage.getItem(key);
    return raw ? JSON.parse(raw) : fallback;
  } catch {
    return fallback;
  }
}

function writeJson(key, value) {
  try {
    window.localStorage.setItem(key, JSON.stringify(value));
    return true;
  } catch {
    return false;
  }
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

export function loadAvailability(contractorId) {
  const base = defaultAvailability();
  const saved = readJson(availabilityKey(contractorId), null);
  if (!saved || typeof saved !== 'object') return base;

  WEEK.forEach(({ key }) => {
    if (saved.days && saved.days[key]) base.days[key] = { ...base.days[key], ...saved.days[key] };
  });
  base.timeOff = Array.isArray(saved.timeOff) ? saved.timeOff : [];
  base.isSet = true;
  return base;
}

export function saveAvailability(contractorId, availability) {
  return writeJson(availabilityKey(contractorId), {
    days: availability.days,
    timeOff: availability.timeOff,
  });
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

const newId = () => `job-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 6)}`;

export function loadJobs() {
  const jobs = readJson(JOBS_KEY, []);
  return Array.isArray(jobs) ? jobs : [];
}

export const saveJobs = (jobs) => writeJson(JOBS_KEY, jobs);

function byDate(a, b) {
  const first = a.scheduledDate || '9999-12-31';
  const second = b.scheduledDate || '9999-12-31';
  return first.localeCompare(second) || String(a.id).localeCompare(String(b.id));
}

export function jobsForUser(user) {
  if (!user) return [];
  const field = user.role === 'contractor' ? 'contractorId' : 'customerId';
  return loadJobs().filter((job) => job[field] === user.id).sort(byDate);
}

/** Merge changes into one job and append an optional history entry. */
export function updateJob(jobId, changes, entry) {
  const jobs = loadJobs();
  const index = jobs.findIndex((job) => job.id === jobId);
  if (index < 0) return null;

  const history = entry
    ? [...(jobs[index].history || []), { at: new Date().toISOString(), ...entry }]
    : jobs[index].history || [];

  jobs[index] = { ...jobs[index], ...changes, history };
  saveJobs(jobs);
  return jobs[index];
}

/**
 * Warnings for a proposed schedule: days or hours the contractor marked off,
 * days off, and overlaps with their other jobs. Warnings do not block saving.
 */
export function checkSchedule(availability, jobs, job, { date, startTime, durationDays }) {
  const warnings = [];
  const days = Array.from({ length: durationDays || 1 }, (_, index) => addDays(date, index));

  days.forEach((iso, index) => {
    const weekday = WEEK.find(({ key }) => key === KEY_BY_WEEKDAY[parseISO(iso).getDay()]);
    const hours = availability.days[weekday.key];

    if (availability.timeOff.includes(iso)) {
      warnings.push(`${formatDate(iso)} is marked as a day off.`);
    } else if (!hours.on) {
      warnings.push(`${weekday.label} (${formatDate(iso, { month: 'short', day: 'numeric' })}) is not one of your working days.`);
    } else if (index === 0 && startTime && (startTime < hours.start || startTime >= hours.end)) {
      warnings.push(`${formatTime(startTime)} is outside your ${weekday.label} hours (${formatTime(hours.start)}-${formatTime(hours.end)}).`);
    }
  });

  jobs
    .filter((other) => other.contractorId === job.contractorId
      && other.id !== job.id
      && other.scheduledDate
      && other.status !== 'completed')
    .forEach((other) => {
      const taken = jobDates(other);
      if (days.some((iso) => taken.includes(iso))) {
        warnings.push(`Overlaps with "${other.title}" for ${other.customerUsername}.`);
      }
    });

  if (warnings.length > 4) {
    const extra = warnings.length - 3;
    return [...warnings.slice(0, 3), `...and ${extra} more.`];
  }
  return warnings;
}

/** When the backend is on, every accepted quote becomes a job (once). */
export async function syncAcceptedQuotes(user) {
  if (!user) return 0;
  const query = user.role === 'contractor' ? `contractorId=${user.id}` : `customerId=${user.id}`;

  try {
    const response = await fetch(`http://localhost:8080/api/quotes?${query}`);
    if (!response.ok) return 0;
    const quotes = await response.json();
    if (!Array.isArray(quotes)) return 0;

    const jobs = loadJobs();
    const known = new Set(jobs.map((job) => job.sourceQuoteId).filter(Boolean));
    let added = 0;

    quotes
      .filter((quote) => quote.status === 'accepted' && !known.has(quote.id))
      .forEach((quote) => {
        jobs.push({
          id: newId(),
          source: 'quote',
          sourceQuoteId: quote.id,
          title: quote.jobTitle,
          trade: quote.contractorTrade || '',
          customerId: quote.customerId,
          customerUsername: quote.customerUsername,
          contractorId: quote.contractorId,
          contractorUsername: quote.contractorUsername,
          location: quote.projectTitle || '',
          scheduledDate: quote.startDate || '',
          startTime: '',
          durationDays: quote.estimatedDays || 1,
          status: 'scheduled',
          history: [{ at: new Date().toISOString(), status: 'scheduled', note: 'Quote accepted' }],
        });
        added += 1;
      });

    if (added > 0) saveJobs(jobs);
    return added;
  } catch {
    return 0;
  }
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

  const jobs = loadJobs();

  SAMPLE_PLAN.forEach((plan, index) => {
    const partner = partners[index];
    const date = addDays(today, plan.offset);
    const statuses = ['scheduled', 'in_progress', 'completed'];

    jobs.push({
      id: newId(),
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
      durationDays: plan.days,
      status: plan.status,
      history: plan.notes.map((note, step) => ({
        at: new Date(`${addDays(date, step)}T09:00:00`).toISOString(),
        status: statuses[Math.min(step, statuses.indexOf(plan.status))],
        note,
      })),
    });
  });

  saveJobs(jobs);
  return SAMPLE_PLAN.length;
}
