import { useRef, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import './MaterialEstimate.css';

const emptyMaterial = (id) => ({ id, name: '', quantity: '', unitCost: '', description: '' });
const money = (cents) => `$${(cents / 100).toFixed(2)}`;

function validate(material) {
  const errors = {};
  const quantity = Number(material.quantity);
  const cost = Number(material.unitCost);
  if (!material.name.trim()) errors.name = 'Enter a material name.';
  if (!material.quantity.trim() || !Number.isFinite(quantity) || quantity <= 0) {
    errors.quantity = 'Enter a quantity greater than zero.';
  }
  if (!material.unitCost.trim() || !Number.isFinite(cost) || cost < 0 || !/^\d+(\.\d{1,2})?$/.test(material.unitCost)) {
    errors.unitCost = 'Enter a cost of zero or more, with up to two decimal places.';
  }
  if (!errors.quantity && !errors.unitCost && !Number.isSafeInteger(Math.round(quantity * Math.round(cost * 100)))) {
    errors.unitCost = 'The amount is too large. Enter a smaller quantity or cost.';
  }
  return errors;
}

function MaterialEstimate() {
  const { state } = useLocation();
  const user = state?.user;
  const nextId = useRef(2);
  const formRef = useRef(null);
  const addRef = useRef(null);
  const [materials, setMaterials] = useState([emptyMaterial(1)]);
  const [errors, setErrors] = useState({});
  const [message, setMessage] = useState('');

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
    return invalid.quantity || invalid.unitCost ? sum : sum + Math.round(Number(material.quantity) * Math.round(Number(material.unitCost) * 100));
  }, 0);
  const totalValid = Number.isSafeInteger(total);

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

  const handleSubmit = (event) => {
    event.preventDefault();
    const nextErrors = {};
    materials.forEach((material) => {
      const invalid = validate(material);
      if (Object.keys(invalid).length) nextErrors[material.id] = invalid;
    });
    if (!materials.length) nextErrors.form = 'Add at least one material.';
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
    setMessage(`submission successful. Estimated total: ${money(total)}.`);
  };

  return (
    <main className="material-estimate">
      <h1>New material estimate</h1>
      <p>List the materials a job needs and what each one costs to work out the total.</p>
      <form ref={formRef} onSubmit={handleSubmit} noValidate>
        {materials.map((material, index) => (
          <fieldset key={material.id}>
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
                onChange={(event) => updateMaterial(material.id, 'description', event.target.value)} />
            </div>
            <button type="button" onClick={() => removeMaterial(material.id)} aria-label={`Remove material ${index + 1}`}>Remove material</button>
          </fieldset>
        ))}
        <button type="button" ref={addRef} onClick={addMaterial}>Add material</button>
        <p className="estimate-total" aria-live="polite">Estimated total: <strong>{totalValid ? money(total) : 'Amount too large'}</strong></p>
        {Object.keys(errors).length > 0 && <p className="estimate-error" role="alert">{errors.form || 'Please correct the highlighted fields.'}</p>}
        <button type="submit">Submit Estimate</button>
        <p className="estimate-confirmation" role="status">{message}</p>
      </form>
      <Link to="/welcome" state={{ user }}>Back to Welcome</Link>
    </main>
  );
}

export default MaterialEstimate;
