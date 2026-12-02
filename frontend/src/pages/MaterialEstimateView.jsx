import { API_BASE } from '../js/api';
import { useEffect, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import './MaterialEstimateView.css';

const money = (amount) => `$${amount.toFixed(2)}`;

function MaterialEstimateView() {
  const { state } = useLocation();
  const user = state?.user;
  const [estimates, setEstimates] = useState(null);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const remove = async (estimate) => {
    if (!window.confirm(`Delete estimate #${estimate.id}?`)) return;
    setNotice('');
    try {
      const response = await fetch(`${API_BASE}/api/material-estimates/${estimate.id}`, {
        method: 'DELETE', credentials: 'include', headers: { 'X-Requested-With': 'TradeMon' },
      });
      const body = await response.json().catch(() => ({}));
      if (!response.ok) throw new Error(body.message || 'That estimate could not be deleted.');
      setEstimates((all) => all.filter((item) => item.id !== estimate.id));
      setNotice(`Estimate #${estimate.id} was deleted.`);
    } catch (failure) {
      setNotice(failure.message || 'Could not reach the server.');
    }
  };

  useEffect(() => {
    const controller = new AbortController();
    async function load() {
      try {
        const response = await fetch(`${API_BASE}/api/material-estimates`, {
          credentials: 'include', signal: controller.signal,
        });
        if (!response.ok) {
          const body = await response.json().catch(() => ({}));
          throw new Error(body.message || 'Could not load material estimates. Please try again.');
        }
        const data = await response.json();
        if (!controller.signal.aborted) setEstimates(data);
      } catch (failure) {
        if (!controller.signal.aborted) setError(failure.message || 'Could not load material estimates.');
      }
    }
    load();
    return () => controller.abort();
  }, []);

  return (
    <main className="material-estimate-view">
      <h1>Past material estimates</h1>
      <p>Material estimates created before, with each material and its cost. All costs are in USD.</p>

      {notice && <p role="status">{notice}</p>}
      {error ? <p role="alert">{error}</p> : estimates === null ? (
        <p role="status">Loading material estimates…</p>
      ) : estimates.length === 0 ? (
        <p className="estimate-view-empty" role="status">No material estimates available</p>
      ) : (
        <div className="estimate-view-list">
          {estimates.map((estimate, index) => {
            const materials = estimate.materials ?? [];
            return (
              <section className="estimate-view-card" key={estimate.id} aria-labelledby={`estimate-view-${index}`}>
                <h2 id={`estimate-view-${index}`}>Estimate #{estimate.id} · Project #{estimate.projectRequestId} · Contractor #{estimate.contractorId}</h2>
                {materials.length === 0 ? <p>No materials provided for this estimate.</p> : (
                  <ul className="estimate-view-materials">
                    {materials.map((material, materialIndex) => (
                      <li key={materialIndex}>
                        <h3>{material.name}</h3>
                        <dl>
                          <div><dt>Quantity</dt><dd>{material.quantity ?? 'Not provided'}</dd></div>
                          <div><dt>Unit cost (USD)</dt><dd>{money(material.unitCost)}</dd></div>
                          <div className="estimate-view-description"><dt>Description</dt><dd>{material.description?.trim() || 'No description provided'}</dd></div>
                          <div><dt>Estimated material cost (USD)</dt><dd>{money(material.lineTotal)}</dd></div>
                        </dl>
                      </li>
                    ))}
                  </ul>
                )}
                <p className="estimate-view-total">Total estimated cost (USD): <strong>{money(estimate.totalCost)}</strong></p>
                {user?.role === 'contractor' && user.id === estimate.contractorId && (
                  <>
                  <Link className="btn btn-secondary btn-small" to="/material-estimate" state={{ user, estimate }}>Edit estimate</Link>
                  <button type="button" className="btn btn-secondary btn-small" onClick={() => remove(estimate)}>
                    Delete estimate
                  </button>
                  </>
                )}
              </section>
            );
          })}
        </div>
      )}

      <Link to={user ? '/welcome' : '/'} state={user ? { user } : undefined}>
        {user ? 'Back to Welcome' : 'Back to Home'}
      </Link>
    </main>
  );
}

export default MaterialEstimateView;
