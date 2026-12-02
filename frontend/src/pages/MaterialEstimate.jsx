import { API_BASE } from '../js/api';
import { useEffect, useRef, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import './MaterialEstimate.css';

const emptyMaterial = (id) => ({ id, name: '', quantity: '', unitCost: '', description: '' });
const money = (cents) => `$${(cents / 100).toFixed(2)}`;

function lineCents(material) {
  const scaled = (value, digits) => {
    const [whole, fraction = ''] = value.split('.');
    return BigInt(whole + fraction.padEnd(digits, '0'));
  };
  // Integer arithmetic keeps half-cent rounding identical to Java BigDecimal.
  return Number((scaled(material.quantity, 3) * scaled(material.unitCost, 2) + 500n) / 1000n);
}

function validate(material) {
  const errors = {};
  const quantity = Number(material.quantity);
  const cost = Number(material.unitCost);
  if (!material.name.trim()) errors.name = 'Enter a material name.';
  else if (material.name.trim().length > 100) errors.name = 'Keep the name to 100 characters or fewer.';
  if (!material.quantity.trim() || !Number.isFinite(quantity) || quantity <= 0 || quantity > 1000000
      || !/^\d+(\.\d{1,3})?$/.test(material.quantity)) {
    errors.quantity = 'Enter a quantity greater than zero and at most 1,000,000, with up to three decimal places.';
  }
  if (!material.unitCost.trim() || !Number.isFinite(cost) || cost < 0 || cost > 1000000 || !/^\d+(\.\d{1,2})?$/.test(material.unitCost)) {
    errors.unitCost = 'Enter a cost from $0 to $1,000,000, with up to two decimal places.';
  }
  if (material.description.trim().length > 1000) errors.description = 'Keep the description to 1,000 characters or fewer.';
  if (!errors.quantity && !errors.unitCost && !Number.isSafeInteger(Math.round(quantity * Math.round(cost * 100)))) {
    errors.unitCost = 'The amount is too large. Enter a smaller quantity or cost.';
  }
  return errors;
}

function MaterialEstimate() {
  const { state } = useLocation();
  const user = state?.user;
  const editing = state?.estimate;
  const nextId = useRef((editing?.materials?.length || 1) + 1);
  const formRef = useRef(null);
  const addRef = useRef(null);
  const [materials, setMaterials] = useState(() => editing ? editing.materials.map((item, index) => ({
    ...item, id: index + 1, quantity: String(item.quantity), unitCost: String(item.unitCost), description: item.description || '',
  })) : [emptyMaterial(1)]);
  const [errors, setErrors] = useState({});
  const [message, setMessage] = useState('');
  const [projects, setProjects] = useState([]);
  const [projectId, setProjectId] = useState(editing ? String(editing.projectRequestId) : '');
  const [loadingProjects, setLoadingProjects] = useState(true);
  const [projectError, setProjectError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const inFlight = useRef(false);

  useEffect(() => {
    if (!user || user.role !== 'contractor') return;
    const controller = new AbortController();
    fetch(`${API_BASE}/api/material-estimates/projects`, {
      credentials: 'include', signal: controller.signal,
    }).then(async (response) => {
      const body = await response.json().catch(() => ({}));
      if (!response.ok) throw new Error(body.message || 'Could not load projects.');
      // An owner may have changed trades since creating this estimate.
      setProjects(editing && !body.some(project => project.id === editing.projectRequestId)
        ? [{ id: editing.projectRequestId, description: 'Original estimate project' }, ...body] : body);
    }).catch((error) => {
      if (error.name !== 'AbortError') setProjectError(error.message === 'Failed to fetch'
        ? 'Could not reach the backend. Start it and reload this page.' : error.message);
    }).finally(() => {
      if (!controller.signal.aborted) setLoadingProjects(false);
    });
    return () => controller.abort();
  }, [user, editing]);

  if (!user || user.role !== 'contractor') {
    return (
      <div className="material-estimate">
        <p>Please log in as a contractor to access this form.</p>
        <Link to="/login/contractor">Contractor Login</Link>
      </div>
    );
  }

  const total = materials.reduce((sum, material) => {
    const invalid = validate(material);
    return invalid.quantity || invalid.unitCost ? sum : sum + lineCents(material);
  }, 0);
  const totalValid = Number.isSafeInteger(total) && total <= 99999999999999;

  const updateMaterial = (id, field, value) => {
    setMaterials((previous) => previous.map((material) => material.id === id ? { ...material, [field]: value } : material));
    setErrors({});
    setMessage('');
  };

  const addMaterial = () => {
    const id = nextId.current++;
    setMaterials((previous) => [...previous, emptyMaterial(id)]);
    setErrors({});
    setMessage('');
    requestAnimationFrame(() => document.getElementById(`material-${id}-name`)?.focus());
  };

  const removeMaterial = (id) => {
    setMaterials((previous) => previous.filter((material) => material.id !== id));
    setErrors({});
    setMessage('');
    addRef.current?.focus();
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (inFlight.current) return;
    const nextErrors = {};
    materials.forEach((material) => {
      const invalid = validate(material);
      if (Object.keys(invalid).length) nextErrors[material.id] = invalid;
    });
    if (!materials.length) nextErrors.form = 'Add at least one material.';
    if (materials.length > 100) nextErrors.form = 'Include at most 100 materials.';
    if (!projectId) nextErrors.form = 'Choose a project.';
    if (!totalValid) nextErrors.form = 'The estimated total is too large. Reduce the amounts.';
    setErrors(nextErrors);
    setMessage('');
    if (Object.keys(nextErrors).length) {
      requestAnimationFrame(() => {
        const firstInvalid = formRef.current?.querySelector('[aria-invalid="true"]');
        (firstInvalid || addRef.current)?.focus();
      });
      return;
    }
    inFlight.current = true;
    setSubmitting(true);
    try {
      const response = await fetch(`${API_BASE}/api/material-estimates${editing ? `/${editing.id}` : ''}`, {
        method: editing ? 'PUT' : 'POST', credentials: 'include',
        headers: { 'Content-Type': 'application/json', 'X-Requested-With': 'TradeMon' },
        body: JSON.stringify({
          projectRequestId: Number(projectId),
          materials: materials.map(({ name, quantity, unitCost, description }) => ({ name, quantity, unitCost, description })),
        }),
      });
      const body = await response.json().catch(() => ({}));
      if (!response.ok) {
        setErrors({ form: body.message || 'Could not save your estimate. Please try again.' });
        return;
      }
      setMessage(`Material estimate #${body.id} ${editing ? 'updated' : 'submitted'} successfully. Estimated total: $${Number(body.totalCost).toFixed(2)}.`);
      if (!editing) setMaterials([emptyMaterial(nextId.current++)]);
    } catch {
      setErrors({ form: 'Could not confirm submission. Check the backend connection before trying again.' });
    } finally {
      inFlight.current = false;
      setSubmitting(false);
    }
  };

  return (
    <main className="material-estimate">
      <h1>{editing ? 'Edit material estimate' : 'New material estimate'}</h1>
      <p>List the materials a job needs and what each one costs to work out the total.</p>
      <form ref={formRef} onSubmit={handleSubmit} noValidate>
        <div className="estimate-field">
          <label htmlFor="estimate-project">Project *</label>
          <select id="estimate-project" value={projectId} required disabled={Boolean(editing) || loadingProjects || submitting}
            onChange={(event) => { setProjectId(event.target.value); setErrors({}); setMessage(''); }}>
            <option value="">{loadingProjects ? 'Loading projects...' : 'Choose an open project in your trade'}</option>
            {projects.map((project) => <option key={project.id} value={project.id}>
              #{project.id} — {project.trade} in {project.location}: {project.description}
            </option>)}
          </select>
          {projectError && <p className="estimate-error" role="alert">{projectError} <Link to="/login/contractor">Log in again</Link></p>}
          {!loadingProjects && !projectError && !projects.length && <p role="status">No open projects in your trade are available.</p>}
        </div>
        {materials.map((material, index) => (
          <fieldset key={material.id} disabled={submitting}>
            <legend>Material {index + 1}</legend>
            {[
              { field: 'name', label: 'Material name', type: 'text' },
              { field: 'quantity', label: 'Quantity needed', type: 'number', min: '0', step: 'any' },
              { field: 'unitCost', label: 'Estimated cost per unit (USD)', type: 'number', min: '0', step: '0.01' },
            ].map(({ field, label, ...attributes }) => {
              const id = `material-${material.id}-${field}`;
              const error = errors[material.id]?.[field];
              return (
                <div className="estimate-field" key={field}>
                  <label htmlFor={id}>{label} *</label>
                  <input {...attributes} id={id} required value={material[field]}
                    onChange={(event) => updateMaterial(material.id, field, event.target.value)}
                    aria-invalid={Boolean(error)} aria-describedby={error ? `${id}-error` : undefined} />
                  {error && <p className="estimate-error" id={`${id}-error`}>{error}</p>}
                </div>
              );
            })}
            <div className="estimate-field">
              <label htmlFor={`material-${material.id}-description`}>Description (optional)</label>
              <textarea id={`material-${material.id}-description`} rows="3" value={material.description}
                maxLength={1000} aria-invalid={Boolean(errors[material.id]?.description)}
                onChange={(event) => updateMaterial(material.id, 'description', event.target.value)} />
              {errors[material.id]?.description && <p className="estimate-error">{errors[material.id].description}</p>}
            </div>
            <button type="button" onClick={() => removeMaterial(material.id)} aria-label={`Remove material ${index + 1}`}>Remove material</button>
          </fieldset>
        ))}
        <button type="button" ref={addRef} onClick={addMaterial} disabled={submitting || materials.length >= 100}>Add material</button>
        <p className="estimate-total" aria-live="polite">Estimated total: <strong>{totalValid ? money(total) : 'Amount too large'}</strong></p>
        {Object.keys(errors).length > 0 && <p className="estimate-error" role="alert">{errors.form || 'Please correct the highlighted fields.'}</p>}
        <button type="submit" disabled={submitting || loadingProjects || Boolean(projectError) || !projects.length}>{submitting ? 'Saving...' : editing ? 'Save changes' : 'Submit Estimate'}</button>
        <p className="estimate-confirmation" role="status">{message}</p>
      </form>
      <Link to="/material-estimates" state={{ user }}>View estimates</Link>
      <Link to="/welcome" state={{ user }}>Back to Welcome</Link>
    </main>
  );
}

export default MaterialEstimate;
