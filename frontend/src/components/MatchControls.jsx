import {
  CRITERIA, DEFAULT_WEIGHTS, IMPORTANCE_LABELS, SORTS, importanceOf, weightFor,
} from '../js/matchMath';

const RADII = [
  { value: '', label: 'Any distance' },
  { value: '5', label: 'Within 5 miles' },
  { value: '10', label: 'Within 10 miles' },
  { value: '25', label: 'Within 25 miles' },
  { value: '50', label: 'Within 50 miles' },
  { value: '100', label: 'Within 100 miles' },
];

/** Today as yyyy-mm-dd in the customer's own time zone. */
function today() {
  const now = new Date();
  const pad = (n) => String(n).padStart(2, '0');
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;
}

/**
 * How the match is made, in the customer's hands: the search radius, the sort
 * order, when the work should start, and how important each part is.
 *
 * Each part has its own setting. The 1 to 5 importance buttons and the slider
 * are two ways to set the same number (importance 3 = 60 on the slider), and
 * changing one part never moves any other part's setting. The server turns
 * the six settings into a weighted average, so a part rated 5 counts five
 * times as much as a part rated 1.
 */
const WEEKDAYS = [['mon', 'Mon'], ['tue', 'Tue'], ['wed', 'Wed'], ['thu', 'Thu'], ['fri', 'Fri'], ['sat', 'Sat'], ['sun', 'Sun']];

export default function MatchControls({
  weights, onWeights, radius, onRadius, sort, onSort, skillsUsed, startDate, onStartDate, days = [], onDays,
}) {
  const setOne = (key, value) => onWeights({ ...weights, [key]: value });

  return (
    <fieldset className="match-controls">
      <legend>Tune the match</legend>

      <div className="filter-row">
        <div className="field">
          <label htmlFor="radius">Search radius</label>
          <select id="radius" value={radius} onChange={(e) => onRadius(e.target.value)}>
            {RADII.map((r) => <option key={r.value} value={r.value}>{r.label}</option>)}
          </select>
        </div>
        <div className="field">
          <label htmlFor="sort">Sort results by</label>
          <select id="sort" value={sort} onChange={(e) => onSort(e.target.value)}>
            {SORTS.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
          </select>
        </div>
        {onStartDate && (
          <div className="field">
            <label htmlFor="start-date">Earliest start</label>
            <input
              id="start-date"
              type="date"
              min={today()}
              value={startDate}
              aria-describedby="start-date-help"
              onChange={(e) => onStartDate(e.target.value)}
            />
            <span className="field-hint" id="start-date-help">
              Contractors with no free day in the two weeks from this date are left out.
            </span>
          </div>
        )}
      </div>
      {onDays && (
        <fieldset className="field">
          <legend>Days that suit you (leave all unticked for any day)</legend>
          <div className="day-picks">
            {WEEKDAYS.map(([key, label]) => (
              <label key={key} className={`day-pick${days.includes(key) ? ' is-active' : ''}`}>
                <input
                  type="checkbox"
                  checked={days.includes(key)}
                  onChange={(e) => onDays(e.target.checked ? [...days, key] : days.filter((d) => d !== key))}
                />
                {' '}{label}
              </label>
            ))}
          </div>
          <span className="field-hint">Only days when you and the contractor are both free count.</span>
        </fieldset>
      )}

      <p className="section-label" id="importance-label">How important is each part? (1 = a little, 5 = most)</p>
      <div className="weight-grid">
        {CRITERIA.map(({ key, label, help }) => {
          const off = key === 'skills' && !skillsUsed;
          const value = Number(weights[key]) || 0;
          const level = importanceOf(value);
          return (
            <div className="weight-row" key={key}>
              <label htmlFor={`weight-${key}`}>{label}</label>
              <div className="importance-buttons" role="group" aria-label={`${label} importance`}>
                {[0, 1, 2, 3, 4, 5].map((n) => (
                  <button
                    key={n}
                    type="button"
                    className={`importance-btn${level === n ? ' is-active' : ''}`}
                    aria-pressed={level === n}
                    aria-label={`${label} importance ${n === 0 ? 'off' : n} (${IMPORTANCE_LABELS[n]})`}
                    title={IMPORTANCE_LABELS[n]}
                    disabled={off}
                    onClick={() => setOne(key, weightFor(n))}
                  >
                    {n === 0 ? 'Off' : n}
                  </button>
                ))}
              </div>
              <input
                id={`weight-${key}`}
                type="range"
                min="0"
                max="100"
                step="5"
                value={value}
                disabled={off}
                aria-describedby={`weight-help-${key}`}
                onChange={(e) => setOne(key, Number(e.target.value))}
              />
              <output htmlFor={`weight-${key}`}>{off ? 'off' : `${value}`}</output>
              <span className="field-hint" id={`weight-help-${key}`}>
                {off ? 'Describe your project to turn skill matching on.' : `${IMPORTANCE_LABELS[level]} importance. ${help}`}
              </span>
            </div>
          );
        })}
      </div>
      <div className="actions actions-inline">
        <button type="button" className="btn btn-secondary btn-small" onClick={() => onWeights({ ...DEFAULT_WEIGHTS })}>
          Reset to defaults
        </button>
        <span className="field-hint">
          Each setting stands on its own: moving one never changes another. The ranking updates as you
          change them. Press Find matches to run it again and save it to your match history.
        </span>
      </div>
    </fieldset>
  );
}
