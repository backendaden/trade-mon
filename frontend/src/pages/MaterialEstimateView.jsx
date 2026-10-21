import { Link, useLocation } from 'react-router-dom';
import './MaterialEstimateView.css';

const money = (cents) => `$${(cents / 100).toFixed(2)}`;

function lineCost(material) {
  const quantity = Number(material.quantity);
  const unitCost = Number(material.unitCost);
  if (material.quantity == null || String(material.quantity).trim() === '' ||
      material.unitCost == null || String(material.unitCost).trim() === '' ||
      !Number.isFinite(quantity) || quantity <= 0 ||
      !Number.isFinite(unitCost) || unitCost < 0) return null;
  const cents = Math.round(quantity * Math.round(unitCost * 100));
  return Number.isSafeInteger(cents) ? cents : null;
}

/**
 * V3 integration: pass estimates from the data-owning parent into this component.
 * Each estimate has a stable id and a materials array. Each material has a stable
 * id, name, quantity, unitCost (USD per unit), and optional description.
 * Quantity and unitCost accept numbers or numeric strings, matching the form.
 * Totals are derived in cents using the submission form's rounding convention.
 * No fetching or persistence takes place here; omitted data renders the empty state.
 * @param {{ estimates?: Array<{ id: string | number, materials: Array<{
 *   id: string | number, name: string, quantity: number | string,
 *   unitCost: number | string, description?: string
 * }> }> }} props
 */
function MaterialEstimateView({ estimates = [] }) {
  const { state } = useLocation();
  const user = state?.user;
  const availableEstimates = estimates ?? [];

  return (
    <main className="material-estimate-view">
      <h1>Past material estimates</h1>
      <p>Material estimates created before, with each material and its cost. All costs are in USD.</p>

      {availableEstimates.length === 0 ? (
        <p className="estimate-view-empty" role="status">No material estimates available</p>
      ) : (
        <div className="estimate-view-list">
          {availableEstimates.map((estimate, index) => {
            const materials = estimate.materials ?? [];
            const costs = materials.map(lineCost);
            const total = costs.reduce((sum, cost) => sum + (cost ?? 0), 0);
            const totalValid = materials.length > 0 && costs.every((cost) => cost !== null) && Number.isSafeInteger(total);

            return (
              <section className="estimate-view-card" key={estimate.id} aria-labelledby={`estimate-view-${index}`}>
                <h2 id={`estimate-view-${index}`}>Estimate {index + 1}</h2>
                {materials.length === 0 ? <p>No materials provided for this estimate.</p> : (
                  <ul className="estimate-view-materials">
                    {materials.map((material, materialIndex) => (
                      <li key={material.id}>
                        <h3>{material.name}</h3>
                        <dl>
                          <div><dt>Quantity</dt><dd>{material.quantity ?? 'Not provided'}</dd></div>
                          <div><dt>Unit cost (USD)</dt><dd>{costs[materialIndex] === null ? 'Unavailable' : money(Math.round(Number(material.unitCost) * 100))}</dd></div>
                          <div className="estimate-view-description"><dt>Description</dt><dd>{material.description?.trim() || 'No description provided'}</dd></div>
                          <div><dt>Estimated material cost (USD)</dt><dd>{costs[materialIndex] === null ? 'Unavailable' : money(costs[materialIndex])}</dd></div>
                        </dl>
                      </li>
                    ))}
                  </ul>
                )}
                <p className="estimate-view-total">Total estimated cost (USD): <strong>{totalValid ? money(total) : 'Unavailable'}</strong></p>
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
