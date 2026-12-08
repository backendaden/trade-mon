import { useState } from 'react';
import { API_BASE } from '../js/api';

const money = (value) => `$${Number(value || 0).toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;

/** A project's two photo sets, each under its own heading. */
export function ProjectPhotoSets({ project, goalHeading = 'How they want it to look' }) {
  return [['The space now', project.photos], [goalHeading, project.inspirationPhotos]]
    .filter(([, set]) => set?.length > 0)
    .map(([heading, set]) => (
      <div key={heading}>
        <p className="section-label">{heading}</p>
        <ul className="work-photos">
          {set.map((src, index) => (
            <li className="work-photo" key={index}>
              <img className="work-photo-img" src={src} alt={`${heading}, photo ${index + 1}`} />
            </li>
          ))}
        </ul>
      </div>
    ));
}

/**
 * A rough materials list and cost range for a project: a standard list for the kinds of job the
 * trade and description mention (RuleEstimator on the server). The owner can ask for one
 * (or a fresh one); everyone else only sees it once it exists.
 */
export function RoughMaterials({ project, canRequest = false, onUpdated }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const estimate = project.roughMaterials;

  const request = async () => {
    setError('');
    setBusy(true);
    try {
      const response = await fetch(`${API_BASE}/api/project-requests/${project.id}/rough-materials`, {
        method: 'POST',
        credentials: 'include',
        headers: { 'X-Requested-With': 'TradeMon' },
      });
      const body = await response.json();
      if (!response.ok) setError(body.message || 'No estimate right now. Try again later.');
      else onUpdated({ ...project, roughMaterials: body });
    } catch {
      setError('Could not reach the server. Try again later.');
    } finally {
      setBusy(false);
    }
  };

  if (!estimate && !canRequest) return null;
  return (
    <section aria-label="Materials estimate">
      {estimate && (
        <>
          <p className="section-label">
            Materials estimate: {money(estimate.lowTotal)} to {money(estimate.highTotal)}
          </p>
          <div className="table-scroll"><table className="table">
            <thead><tr><th scope="col">Material</th><th scope="col">Amount</th><th scope="col">Cost range</th></tr></thead>
            <tbody>
              {estimate.items.map((item, index) => (
                <tr key={index}>
                  <td>{item.name}</td>
                  <td>{item.quantity}</td>
                  <td>{money(item.lowCost)} to {money(item.highCost)}</td>
                </tr>
              ))}
            </tbody>
          </table></div>
          <p className="field-hint">
            {estimate.notes} A rough guide, materials only (no labor). Not a quote.
          </p>
        </>
      )}
      {canRequest && (
        <button type="button" className="btn btn-secondary btn-small" onClick={request} disabled={busy}>
          {busy ? 'Estimating materials...' : estimate ? 'Update materials estimate' : 'Estimate materials'}
        </button>
      )}
      {error && <p className="field-error" role="alert">{error}</p>}
    </section>
  );
}
