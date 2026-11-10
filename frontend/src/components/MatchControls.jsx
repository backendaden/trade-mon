import { CRITERIA, DEFAULT_WEIGHTS, SORTS, normalizeWeights } from '../js/matchMath';

const RADII = [
  { value: '', label: 'Any distance' },
  { value: '5', label: 'Within 5 miles' },
  { value: '10', label: 'Within 10 miles' },
  { value: '25', label: 'Within 25 miles' },
  { value: '50', label: 'Within 50 miles' },
  { value: '100', label: 'Within 100 miles' },
];

/**
 * How the match is made, in the customer's hands: the search radius, the sort
 * order and how much each criterion counts. The percentage beside each slider
 * is its share of the final score after the weights are scaled to add up to 100.
 */
export default function MatchControls({ weights, onWeights, radius, onRadius, sort, onSort, skillsUsed }) {
  const shares = normalizeWeights(weights, skillsUsed);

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
      </div>

      <p className="section-label">How much each part counts</p>
      <div className="weight-grid">
        {CRITERIA.map(({ key, label, help }) => {
          const off = key === 'skills' && !skillsUsed;
          return (
            <div className="weight-row" key={key}>
              <label htmlFor={`weight-${key}`}>{label}</label>
              <input
                id={`weight-${key}`}
                type="range"
                min="0"
                max="100"
                step="5"
                value={weights[key]}
                disabled={off}
                aria-describedby={`weight-help-${key}`}
                onChange={(e) => onWeights({ ...weights, [key]: Number(e.target.value) })}
              />
              <output htmlFor={`weight-${key}`}>{off ? 'off' : `${Math.round(shares[key])}%`}</output>
              <span className="field-hint" id={`weight-help-${key}`}>
                {off ? 'Describe your project to turn skill matching on.' : help}
              </span>
            </div>
          );
        })}
      </div>
      <div className="actions actions-inline">
        <button type="button" className="btn btn-secondary btn-small" onClick={() => onWeights({ ...DEFAULT_WEIGHTS })}>
          Reset weights
        </button>
        <span className="field-hint">The ranking updates as you move a slider. Press Find matches to run it again and save it to your match history.</span>
      </div>
    </fieldset>
  );
}
