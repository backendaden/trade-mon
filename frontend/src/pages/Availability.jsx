import { useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import AppShell from '../components/AppShell';
import {
  WEEK,
  availabilitySummary,
  defaultAvailability,
  formatDate,
  isValidISO,
  loadAvailability,
  saveAvailability,
  todayISO,
} from '../js/jobs';
import './Scheduling.css';

function validateHours(days) {
  const problems = {};
  WEEK.forEach(({ key, label }) => {
    const day = days[key];
    if (!day.on) return;
    if (!day.start || !day.end) problems[key] = `Set both a start and an end time for ${label}.`;
    else if (day.end <= day.start) problems[key] = `${label} must end after it starts.`;
  });
  return problems;
}

function Availability() {
  const { state } = useLocation();
  const user = state?.user;

  const [availability, setAvailability] = useState(() => (user ? loadAvailability(user.id) : defaultAvailability()));
  const [problems, setProblems] = useState({});
  const [offDate, setOffDate] = useState('');
  const [offError, setOffError] = useState('');
  const [saved, setSaved] = useState('');
  const [formError, setFormError] = useState('');

  if (!user || user.role !== 'contractor') {
    return (
      <main className="page">
        <div className="card">
          <h1>Contractors only</h1>
          <p className="lede">Log in as a contractor to set your availability.</p>
          <Link to="/login/contractor">Contractor login</Link>
        </div>
      </main>
    );
  }

  const changeDay = (key, changes) => {
    setAvailability((previous) => ({
      ...previous,
      days: { ...previous.days, [key]: { ...previous.days[key], ...changes } },
    }));
    setProblems((previous) => ({ ...previous, [key]: '' }));
    setSaved('');
  };

  const applyWeekdayPreset = () => {
    setAvailability((previous) => ({ ...previous, days: defaultAvailability().days }));
    setProblems({});
    setSaved('');
  };

  const addTimeOff = () => {
    if (!isValidISO(offDate)) {
      setOffError('Pick a date to mark as a day off.');
      return;
    }
    if (offDate < todayISO()) {
      setOffError('That date has already passed. Pick today or a later date.');
      return;
    }
    if (availability.timeOff.includes(offDate)) {
      setOffError(`${formatDate(offDate)} is already marked as a day off.`);
      return;
    }
    setAvailability((previous) => ({
      ...previous,
      timeOff: [...previous.timeOff, offDate].sort(),
    }));
    setOffDate('');
    setOffError('');
    setSaved('');
  };

  const removeTimeOff = (iso) => {
    setAvailability((previous) => ({
      ...previous,
      timeOff: previous.timeOff.filter((date) => date !== iso),
    }));
    setSaved('');
  };

  const handleSubmit = (e) => {
    e.preventDefault();
    setFormError('');
    setSaved('');

    const found = validateHours(availability.days);
    setProblems(found);
    if (Object.keys(found).length > 0) {
      setFormError('Fix the highlighted days, then save again.');
      return;
    }
    if (!WEEK.some(({ key }) => availability.days[key].on)) {
      setFormError('Turn on at least one working day so customers can book you.');
      return;
    }

    if (saveAvailability(user.id, availability)) {
      setAvailability((previous) => ({ ...previous, isSet: true }));
      setSaved('Availability saved. New jobs will be checked against these hours.');
    } else {
      setFormError('This browser could not save your availability. Check that storage is not blocked.');
    }
  };

  return (
    <AppShell
      user={user}
      title="Availability"
      lede="Set the days and hours you work, and block out days off. Scheduling warns you when a job falls outside them."
    >
      <form className="card form" onSubmit={handleSubmit} noValidate>
        <div className="card-head">
          <div>
            <h2>Weekly hours</h2>
            <p className="muted">Currently: {availabilitySummary(availability)}</p>
          </div>
          <button type="button" className="btn btn-secondary btn-small" onClick={applyWeekdayPreset}>
            Reset to Mon-Fri, 8 to 5
          </button>
        </div>

        <div className="week-list">
          {WEEK.map(({ key, label }) => {
            const day = availability.days[key];
            return (
              <div key={key}>
                <div className={`day-row${day.on ? '' : ' is-off'}`}>
                  <label className="day-toggle">
                    <input
                      type="checkbox"
                      checked={day.on}
                      onChange={(e) => changeDay(key, { on: e.target.checked })}
                    />
                    {label}
                  </label>
                  {day.on ? (
                    <div className="day-times">
                      <label className="muted" htmlFor={`${key}-start`}>From</label>
                      <input
                        id={`${key}-start`}
                        type="time"
                        value={day.start}
                        aria-invalid={problems[key] ? 'true' : undefined}
                        onChange={(e) => changeDay(key, { start: e.target.value })}
                      />
                      <label className="muted" htmlFor={`${key}-end`}>to</label>
                      <input
                        id={`${key}-end`}
                        type="time"
                        value={day.end}
                        aria-invalid={problems[key] ? 'true' : undefined}
                        onChange={(e) => changeDay(key, { end: e.target.value })}
                      />
                    </div>
                  ) : (
                    <span className="muted">Not working</span>
                  )}
                </div>
                {problems[key] && <p className="field-error" role="alert">{problems[key]}</p>}
              </div>
            );
          })}
        </div>

        <div className="field">
          <h2>Days off</h2>
          <p className="muted">Vacations, holidays or anything else. These days are blocked on your calendar.</p>
          <div className="add-row">
            <div className="field">
              <label htmlFor="time-off">Date</label>
              <input
                id="time-off"
                type="date"
                min={todayISO()}
                value={offDate}
                aria-invalid={offError ? 'true' : undefined}
                onChange={(e) => { setOffDate(e.target.value); setOffError(''); }}
              />
            </div>
            <button type="button" className="btn btn-secondary" onClick={addTimeOff}>Add day off</button>
          </div>
          {offError && <p className="field-error" role="alert">{offError}</p>}

          {availability.timeOff.length === 0 ? (
            <p className="muted">No days off added.</p>
          ) : (
            <ul className="chip-list">
              {availability.timeOff.map((iso) => (
                <li className="chip" key={iso}>
                  {formatDate(iso)}
                  <button type="button" aria-label={`Remove ${formatDate(iso)}`} onClick={() => removeTimeOff(iso)}>
                    &times;
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>

        {formError && <p className="form-error" role="alert">{formError}</p>}
        {saved && <p className="form-success" role="status">{saved}</p>}

        <div className="actions actions-inline">
          <button type="submit" className="btn btn-primary">Save availability</button>
          <Link className="btn btn-secondary" to="/schedule" state={{ user }}>View schedule</Link>
        </div>
      </form>
    </AppShell>
  );
}

export default Availability;
