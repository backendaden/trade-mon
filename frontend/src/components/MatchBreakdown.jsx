import { matchCriteria, numberValue } from './matchDetails';

/**
 * One contractor's score, criterion by criterion: what was measured, the
 * 0-to-100 score it earned, the weight it carried and the points it added.
 * The bar is a picture of the points; the numbers say the same thing.
 */
export default function MatchBreakdown({ contractor, weights }) {
  const rows = matchCriteria(contractor);
  const maxPoints = Math.max(1, ...rows.map((row) => row.points ?? 0));

  return (
    <details className="match-breakdown">
      <summary>How this score was made</summary>
      <p>Overall match score: {numberValue(contractor.matchScore, ' out of 100')}</p>
      <div className="table-scroll" tabIndex={0} role="region" aria-label="Match score details">
        <table className="match-details-table">
          <caption>Each row is one part of the score: what was measured, its score out of 100, its weight and the points it adds.</caption>
          <thead><tr>
            <th scope="col">Criterion</th>
            <th scope="col">What was measured</th>
            <th scope="col">Score</th>
            <th scope="col">Weight</th>
            <th scope="col">Points added</th>
          </tr></thead>
          <tbody>
            {rows.map((row) => {
              const weight = weights?.[row.key];
              return (
                <tr key={row.key}>
                  <th scope="row">{row.label}</th>
                  <td>{row.value}</td>
                  <td>{numberValue(row.score, ' / 100')}</td>
                  <td>{typeof weight === 'number' ? `${Math.round(weight * 10) / 10}%` : 'Not available'}</td>
                  <td>
                    <span className="points-cell">
                      <span>{row.contribution}</span>
                      {row.points != null && (
                        <span className="points-bar" aria-hidden="true">
                          <span style={{ width: `${Math.min(100, (row.points / maxPoints) * 100)}%` }} />
                        </span>
                      )}
                    </span>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
      <p className="field-hint">Points are the score multiplied by the weight, and they add up to the overall score. A weight of 0% means that part is not counted.</p>
    </details>
  );
}
