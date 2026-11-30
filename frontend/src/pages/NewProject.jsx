import { API_BASE } from '../js/api';
import { useState } from 'react';
import { useLocation, useNavigate, Link } from 'react-router-dom';
import AppShell from '../components/AppShell';
import {
  MAX_PHOTOS,
  checkPhotoFile,
  shrinkPhoto,
} from '../js/projectPhotos';
import './NewProject.css';

const TRADES = ['General Carpentry', 'Electrical', 'Plumbing', 'HVAC', 'Tiling/Flooring'];
const DESCRIPTION_MIN = 15;
const DESCRIPTION_MAX = 1000;

function validateField(name, value) {
  const text = String(value ?? '').trim();

  switch (name) {
    case 'description':
      if (text === '') return 'Describe the work you want done so contractors know what they are quoting.';
      if (text.length < DESCRIPTION_MIN) {
        return `Add a little more detail. Use at least ${DESCRIPTION_MIN} characters.`;
      }
      if (text.length > DESCRIPTION_MAX) return `Keep the description to ${DESCRIPTION_MAX} characters or fewer.`;
      return '';
    case 'location':
      return /^\d{5}$/.test(text) ? '' : 'Enter a 5 digit ZIP code for where the work will happen, for example 16057.';
    default:
      return '';
  }
}

function NewProject() {
  const { state } = useLocation();
  const navigate = useNavigate();
  const user = state?.user;

  const [trade, setTrade] = useState(TRADES[0]);
  const [description, setDescription] = useState('');
  const [location, setLocation] = useState(user?.serviceArea || '');
  const [photos, setPhotos] = useState([]);
  const [errors, setErrors] = useState({});
  const [formError, setFormError] = useState('');
  const [photoError, setPhotoError] = useState('');
  const [dragging, setDragging] = useState(false);
  const [processing, setProcessing] = useState(false);
  const [saving, setSaving] = useState(false);
  const [created, setCreated] = useState(null);

  if (!user || user.role !== 'customer') {
    return (
      <main className="page">
        <div className="card">
          <h1>Customers only</h1>
          <p className="lede">Log in as a customer to start a project request.</p>
          <Link to="/login/customer">Customer login</Link>
        </div>
      </main>
    );
  }

  const values = { description, location };

  const handleBlur = (name) => {
    setErrors((previous) => ({ ...previous, [name]: validateField(name, values[name]) }));
  };

  const clearError = (name) => {
    if (errors[name]) setErrors((previous) => ({ ...previous, [name]: '' }));
  };

  const addFiles = async (fileList) => {
    const files = Array.from(fileList || []);
    if (files.length === 0) return;

    const problems = [];
    const room = MAX_PHOTOS - photos.length;
    if (room <= 0) {
      setPhotoError(`You can add up to ${MAX_PHOTOS} photos. Remove one to add another.`);
      return;
    }
    if (files.length > room) {
      problems.push(`Only ${MAX_PHOTOS} photos fit, so the extra ones were skipped.`);
    }

    const usable = [];
    files.slice(0, room).forEach((file) => {
      const problem = checkPhotoFile(file);
      if (problem) problems.push(problem);
      else usable.push(file);
    });

    setProcessing(true);
    const added = [];
    for (const [index, file] of usable.entries()) {
      try {
        const src = await shrinkPhoto(file);
        added.push({ id: `${Date.now()}-${index}`, name: file.name, src });
      } catch (error) {
        problems.push(error.message);
      }
    }
    setProcessing(false);

    if (added.length > 0) setPhotos((previous) => [...previous, ...added]);
    setPhotoError(problems.join(' '));
  };

  const handleFileInput = (e) => {
    addFiles(e.target.files);
    e.target.value = '';
  };

  const handleDragOver = (e) => {
    e.preventDefault();
    setDragging(true);
  };

  const handleDragLeave = () => setDragging(false);

  const handleDrop = (e) => {
    e.preventDefault();
    setDragging(false);
    addFiles(e.dataTransfer.files);
  };

  const removePhoto = (id) => {
    setPhotos((previous) => previous.filter((photo) => photo.id !== id));
    setPhotoError('');
  };

  const startAnother = () => {
    setCreated(null);
    setDescription('');
    setPhotos([]);
    setErrors({});
    setFormError('');
    setPhotoError('');
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setFormError('');

    const found = {};
    Object.keys(values).forEach((name) => {
      const problem = validateField(name, values[name]);
      if (problem) found[name] = problem;
    });
    setErrors(found);
    if (Object.keys(found).length > 0) {
      setFormError('Fix the highlighted fields, then save again.');
      return;
    }

    setSaving(true);
    try {
      const response = await fetch(`${API_BASE}/api/project-requests`, {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json', 'X-Requested-With': 'TradeMon' },
        body: JSON.stringify({
          customerId: user.id,
          trade,
          description: description.trim(),
          location: location.trim(),
          photos: photos.map(photo => photo.src),
        }),
      });
      const body = await response.json();

      if (!response.ok) {
        setFormError(body.message || 'The project request could not be saved. Check the fields and try again.');
        return;
      }

      const photosSaved = true; // The project and photos commit together in PostgreSQL.
      setCreated({ project: body, photos, photosSaved });
    } catch {
      setFormError('Could not reach the server. Check the backend connection and try again.');
    } finally {
      setSaving(false);
    }
  };

  /* ---------------------------------------------------------------- */
  /* Confirmation                                                      */
  /* ---------------------------------------------------------------- */
  if (created) {
    const { project } = created;

    return (
      <AppShell user={user} title="Project request saved" lede="Contractors in your trade can now quote on it.">
        <section className="card confirm-card" role="status">
          <div className="confirm-head">
            <span className="confirm-check" aria-hidden="true">&#10003;</span>
            <div>
              <h2>Your request is in</h2>
              <p className="muted">We ranked contractors for it as soon as it was saved.</p>
            </div>
          </div>

          <dl className="confirm-summary">
            <div className="confirm-row"><dt>Trade</dt><dd>{project.trade}</dd></div>
            <div className="confirm-row"><dt>ZIP code</dt><dd>{project.location}</dd></div>
            <div className="confirm-row"><dt>Work</dt><dd className="prewrap">{project.description}</dd></div>
            <div className="confirm-row">
              <dt>Photos</dt>
              <dd>{created.photos.length === 0 ? 'None added' : `${created.photos.length} attached`}</dd>
            </div>
          </dl>

          {created.photos.length > 0 && (
            <ul className="photo-grid">
              {created.photos.map((photo) => (
                <li className="photo-thumb" key={photo.id}>
                  <img src={photo.src} alt={`Project photo: ${photo.name}`} />
                </li>
              ))}
            </ul>
          )}

          {!created.photosSaved && (
            <p className="form-error" role="alert">
              The request was saved, but this browser had no room to keep the photos.
            </p>
          )}

          <div className="actions actions-inline">
            <button
              type="button"
              className="btn btn-primary"
              onClick={() => navigate(`/projects/${project.id}/matches`, { state: { user } })}
            >
              See matches
            </button>
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => navigate('/projects', { state: { user } })}
            >
              My projects
            </button>
            <button type="button" className="btn btn-secondary" onClick={startAnother}>
              Start another
            </button>
          </div>
        </section>
      </AppShell>
    );
  }

  /* ---------------------------------------------------------------- */
  /* Form                                                              */
  /* ---------------------------------------------------------------- */
  return (
    <AppShell
      user={user}
      title="New project request"
      lede="Tell us what you need done. Matching runs as soon as you save it."
    >
      <div className="card">
        <form className="form" onSubmit={handleSubmit} noValidate>
          <div className="field">
            <label htmlFor="trade">Trade category</label>
            <select id="trade" value={trade} onChange={(e) => setTrade(e.target.value)}>
              {TRADES.map((t) => (
                <option key={t} value={t}>{t}</option>
              ))}
            </select>
          </div>

          <div className="field">
            <label htmlFor="description">What work do you want done?</label>
            <p className="field-hint" id="description-hint">
              Name the part of the house and what is wrong, and describe what your photos show. For example:
              shingles are missing on the back of the roof and water leaks into the kitchen ceiling.
              Contractors who list that kind of work are ranked first.
            </p>
            <textarea
              id="description"
              rows="5"
              value={description}
              aria-invalid={errors.description ? 'true' : undefined}
              aria-describedby={errors.description ? 'description-hint description-error' : 'description-hint'}
              onChange={(e) => { setDescription(e.target.value); clearError('description'); }}
              onBlur={() => handleBlur('description')}
            />
            <p className={`char-count${description.length > DESCRIPTION_MAX ? ' is-over' : ''}`}>
              {description.length} / {DESCRIPTION_MAX}
            </p>
            {errors.description && (
              <p className="field-error" id="description-error" role="alert">{errors.description}</p>
            )}
          </div>

          <div className="field">
            <label htmlFor="location">Project ZIP code</label>
            <input
              id="location"
              inputMode="numeric"
              autoComplete="postal-code"
              value={location}
              aria-invalid={errors.location ? 'true' : undefined}
              aria-describedby={errors.location ? 'location-error' : undefined}
              onChange={(e) => { setLocation(e.target.value); clearError('location'); }}
              onBlur={() => handleBlur('location')}
            />
            {errors.location && (
              <p className="field-error" id="location-error" role="alert">{errors.location}</p>
            )}
          </div>

          <div className="field">
            <p className="section-label" id="photos-label">Photos (optional)</p>
            <div
              className={`dropzone${dragging ? ' is-dragging' : ''}`}
              onDragOver={handleDragOver}
              onDragLeave={handleDragLeave}
              onDrop={handleDrop}
            >
              <input
                id="project-photos"
                className="photo-input"
                type="file"
                accept="image/jpeg,image/png,image/webp"
                multiple
                aria-labelledby="photos-label"
                onChange={handleFileInput}
              />
              <p>{processing ? 'Preparing photos...' : 'Drag photos here, or'}</p>
              <label className="btn btn-secondary btn-small photo-choose" htmlFor="project-photos">
                Choose photos
              </label>
              <p className="muted">
                JPG, PNG or WebP. Up to {MAX_PHOTOS} photos. {photos.length} of {MAX_PHOTOS} added.
              </p>
            </div>

            {photoError && <p className="field-error" role="alert">{photoError}</p>}

            {photos.length > 0 && (
              <ul className="photo-grid">
                {photos.map((photo) => (
                  <li className="photo-thumb" key={photo.id}>
                    <img src={photo.src} alt={`Project photo: ${photo.name}`} />
                    <button
                      type="button"
                      className="photo-remove"
                      aria-label={`Remove ${photo.name}`}
                      onClick={() => removePhoto(photo.id)}
                    >
                      &times;
                    </button>
                  </li>
                ))}
              </ul>
            )}
          </div>

          {formError && <p className="form-error" role="alert">{formError}</p>}

          <button type="submit" className="btn btn-primary btn-full" disabled={saving || processing}>
            {saving ? 'Saving...' : 'Save and find matches'}
          </button>
        </form>
      </div>
    </AppShell>
  );
}

export default NewProject;
