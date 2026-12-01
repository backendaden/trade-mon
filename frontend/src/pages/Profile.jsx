import { API_BASE } from '../js/api';
import { useRef, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import AppShell from '../components/AppShell';
import DeleteAccount from '../components/DeleteAccount';
import Lightbox from '../components/Lightbox';
import SkillInput from '../components/SkillInput';
import './Profile.css';

const TRADES = ['General Carpentry', 'Electrical', 'Plumbing', 'HVAC', 'Tiling/Flooring'];
const ABOUT_LIMIT = 500;

// Read legacy browser drafts without deleting them; Save persists through the API.
const extrasKey = (id) => `trademon-profile-${id}`;

function loadExtras(id) {
  const empty = { email: '', phone: '', about: '' };
  try {
    return { ...empty, ...JSON.parse(window.localStorage.getItem(extrasKey(id)) || '{}') };
  } catch {
    return empty;
  }
}

function validateField(name, value) {
  const text = String(value ?? '').trim();

  switch (name) {
    case 'serviceArea':
      return /^\d{5}$/.test(text) ? '' : 'Enter a 5 digit ZIP code, for example 16057.';
    case 'trade':
      return TRADES.includes(text) ? '' : 'Choose one of the five trades.';
    case 'experienceYears': {
      const years = Number(text);
      return text !== '' && Number.isInteger(years) && years >= 0 && years <= 60
        ? '' : 'Enter whole years of experience, from 0 to 60.';
    }
    case 'email':
      return text === '' || /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(text)
        ? '' : 'Enter an email like name@example.com.';
    case 'phone':
      return text === '' || text.replace(/\D/g, '').length === 10
        ? '' : 'Enter a 10 digit phone number.';
    case 'about':
      return text.length <= ABOUT_LIMIT ? '' : `Keep this to ${ABOUT_LIMIT} characters or fewer.`;
    default:
      return '';
  }
}

function formatPhone(value) {
  const digits = String(value || '').replace(/\D/g, '');
  if (digits.length !== 10) return value;
  return `(${digits.slice(0, 3)}) ${digits.slice(3, 6)}-${digits.slice(6)}`;
}

function Profile() {
  const { state } = useLocation();
  const navigate = useNavigate();
  const user = state?.user;

  const [extras] = useState(() => (user ? loadExtras(user.id) : null));
  const [editing, setEditing] = useState(false);
  const [values, setValues] = useState({});
  const [errors, setErrors] = useState({});
  const [formError, setFormError] = useState('');
  const [message, setMessage] = useState('');
  const [saving, setSaving] = useState(false);

  // Contractor work photos, managed here against the API.
  const [photoIds, setPhotoIds] = useState(user?.workPhotoIds || []);
  const [photoBusy, setPhotoBusy] = useState(false);
  const [photoError, setPhotoError] = useState('');
  const [photoMessage, setPhotoMessage] = useState('');
  const [lightbox, setLightbox] = useState(null);
  const fileInputRef = useRef(null);

  const addPhotos = async (fileList) => {
    const files = Array.from(fileList || []);
    if (files.length === 0) return;
    setPhotoBusy(true);
    setPhotoError('');
    setPhotoMessage('');
    try {
      const form = new FormData();
      files.forEach((file) => form.append('photos', file));
      // No Content-Type header: the browser sets the multipart boundary itself.
      const response = await fetch(`${API_BASE}/api/work-photos`, {
        method: 'POST',
        credentials: 'include',
        headers: { 'X-Requested-With': 'TradeMon' },
        body: form,
      });
      const body = await response.json().catch(() => ({}));
      if (response.ok) {
        setPhotoIds(body.workPhotoIds || []);
        setPhotoMessage(files.length === 1 ? 'Photo added.' : 'Photos added.');
      } else {
        setPhotoError(body.message || 'Your photos could not be added. Try again.');
      }
    } catch {
      setPhotoError('Could not reach the server. Check the backend connection and try again.');
    } finally {
      setPhotoBusy(false);
    }
  };

  const removePhoto = async (id) => {
    setPhotoBusy(true);
    setPhotoError('');
    setPhotoMessage('');
    try {
      const response = await fetch(`${API_BASE}/api/work-photos/${id}`, {
        method: 'DELETE',
        credentials: 'include',
        headers: { 'X-Requested-With': 'TradeMon' },
      });
      const body = await response.json().catch(() => ({}));
      if (response.ok) {
        setPhotoIds(body.workPhotoIds || []);
        setPhotoMessage('Photo removed.');
      } else {
        setPhotoError(body.message || 'The photo could not be removed. Try again.');
      }
    } catch {
      setPhotoError('Could not reach the server. Check the backend connection and try again.');
    } finally {
      setPhotoBusy(false);
    }
  };

  if (!user) {
    return (
      <main className="page">
        <div className="card">
          <h1>You are signed out</h1>
          <p className="lede">Log in to see your profile.</p>
          <Link to="/">Back to start</Link>
        </div>
      </main>
    );
  }

  const isContractor = user.role === 'contractor';
  const accountHasContact = Boolean(user.email);
  const shownFields = isContractor
    ? ['serviceArea', 'trade', 'experienceYears', 'skills', 'email', 'phone', 'about']
    : ['serviceArea', 'email', 'phone', 'about'];
  // Email and phone are only editable here when the account has none of its own.
  const fieldNames = shownFields.filter(name => (name !== 'email' || !user.email) && (name !== 'phone' || !user.phone));

  const current = {
    serviceArea: user.serviceArea || '',
    trade: user.trade || '',
    experienceYears: user.experienceYears ?? '',
    ...extras,
    email: user.email || extras?.email || '',
    phone: user.phone || extras?.phone || '',
    about: user.bio ?? extras?.about ?? '',
    ...(isContractor ? { skills: user.skills || [], about: user.bio || '' } : {}),
  };

  const filled = shownFields.filter((name) => String(current[name] ?? '').trim() !== '').length;
  const completeness = Math.round((filled / shownFields.length) * 100);

  const startEditing = () => {
    setValues({
      serviceArea: current.serviceArea,
      trade: current.trade || TRADES[0],
      experienceYears: String(current.experienceYears),
      skills: current.skills || [],
      email: current.email,
      phone: current.phone,
      about: current.about,
    });
    setErrors({});
    setFormError('');
    setMessage('');
    setEditing(true);
  };

  const cancelEditing = () => {
    setEditing(false);
    setErrors({});
    setFormError('');
  };

  const handleChange = (name, value) => {
    setValues((previous) => ({ ...previous, [name]: value }));
    if (errors[name]) setErrors((previous) => ({ ...previous, [name]: '' }));
  };

  const handleBlur = (name) => {
    setErrors((previous) => ({ ...previous, [name]: validateField(name, values[name]) }));
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setFormError('');

    const found = {};
    fieldNames.forEach((name) => {
      const problem = validateField(name, values[name]);
      if (problem) found[name] = problem;
    });
    setErrors(found);
    if (Object.keys(found).length > 0) {
      setFormError('Fix the highlighted fields, then save again.');
      return;
    }

    const payload = { serviceArea: values.serviceArea.trim(), bio: values.about.trim(), email: values.email.trim(), phone: values.phone.trim() };
    if (isContractor) {
      payload.trade = values.trade;
      payload.experienceYears = parseInt(values.experienceYears, 10);
      payload.skills = values.skills;
      payload.bio = values.about.trim();
    }

    setSaving(true);
    try {
      const response = await fetch(`${API_BASE}/api/users/${user.id}`, {
        method: 'PUT',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json', 'X-Requested-With': 'TradeMon' },
        body: JSON.stringify(payload),
      });
      const body = await response.json().catch(() => ({}));

      if (!response.ok) {
        setFormError(body.message || 'Your profile could not be saved. Try again.');
        return;
      }

      setEditing(false);
      setMessage('Your profile was saved.');
      // Carry the updated account into every page that reads it from router state.
      navigate('/profile', { replace: true, state: { user: body } });
    } catch {
      setFormError('Could not reach the server. Check the backend connection and try again.');
    } finally {
      setSaving(false);
    }
  };

  const fieldProps = (name) => ({
    id: `profile-${name}`,
    value: values[name] ?? '',
    onChange: (e) => handleChange(name, e.target.value),
    onBlur: () => handleBlur(name),
    'aria-invalid': errors[name] ? 'true' : undefined,
    'aria-describedby': errors[name] ? `profile-${name}-error` : undefined,
  });

  const fieldError = (name) => (errors[name]
    ? <p className="field-error" id={`profile-${name}-error`} role="alert">{errors[name]}</p>
    : null);

  const credentials = [
    ['License number', user.licenseNumber],
    ['Insurance', user.insuranceCompany
      ? `${user.insuranceCompany}${user.insurancePolicy ? `, policy ${user.insurancePolicy}` : ''}` : ''],
    ['Business registration', user.businessRegistration],
  ];

  const rows = [
    ...(user.fullName ? [['Name', user.fullName]] : []),
    ['ZIP code', current.serviceArea],
    ...(isContractor
      ? [
        ['Trade', current.trade],
        ['Experience', current.experienceYears === '' ? '' : `${current.experienceYears} years`],
        ['Good at', current.skills.join(', ')],
      ]
      : []),
    ['Email', current.email],
    ['Phone', formatPhone(current.phone)],
    ...(isContractor && accountHasContact ? credentials : []),
    [isContractor ? 'About your business' : 'Work you want done', current.about],
  ];

  return (
    <AppShell
      user={user}
      title="Your profile"
      lede={isContractor
        ? 'Customers see this when they find you in their matches.'
        : 'Keep your details current so contractors can reach you.'}
    >
      {message && <p className="form-success" role="status">{message}</p>}

      <section className="card profile-card">
        <div className="profile-head">
          <span className="avatar" aria-hidden="true">{(user.fullName || user.username).charAt(0).toUpperCase()}</span>
          <div className="profile-who">
            <h2>{user.fullName || user.username}</h2>
            {user.fullName && <p className="muted">@{user.username}</p>}
            <span className="tag">{isContractor ? 'Contractor' : 'Customer'}</span>
          </div>
          {!editing && (
            <button type="button" className="btn btn-secondary btn-small profile-edit" onClick={startEditing}>
              Edit profile
            </button>
          )}
        </div>

        <div className="profile-meter">
          <p className="section-label" id="profile-meter-label">Profile {completeness}% complete</p>
          <div
            className="meter"
            role="progressbar"
            aria-labelledby="profile-meter-label"
            aria-valuemin="0"
            aria-valuemax="100"
            aria-valuenow={completeness}
          >
            <div className="meter-fill" style={{ width: `${completeness}%` }} />
          </div>
        </div>

        {!editing && (
          <dl className="profile-details">
            {rows.map(([label, value]) => (
              <div className="profile-row" key={label}>
                <dt>{label}</dt>
                <dd className={String(value ?? '').trim() ? 'prewrap' : 'muted'}>
                  {String(value ?? '').trim() || 'Not added yet'}
                </dd>
              </div>
            ))}
          </dl>
        )}

        {editing && (
          <form className="form" onSubmit={handleSubmit} noValidate>
            <div className="filter-row">
              <div className="field">
                <label htmlFor="profile-serviceArea">ZIP code</label>
                <input {...fieldProps('serviceArea')} inputMode="numeric" autoComplete="postal-code" />
                {fieldError('serviceArea')}
              </div>

              {isContractor && (
                <div className="field">
                  <label htmlFor="profile-experienceYears">Years of experience</label>
                  <input {...fieldProps('experienceYears')} type="number" min="0" max="60" />
                  {fieldError('experienceYears')}
                </div>
              )}
            </div>

            {isContractor && (
              <div className="field">
                <label htmlFor="profile-trade">Trade</label>
                <select {...fieldProps('trade')}>
                  {TRADES.map((trade) => (
                    <option key={trade} value={trade}>{trade}</option>
                  ))}
                </select>
                {fieldError('trade')}
              </div>
            )}

            {isContractor && (
              <SkillInput
                id="profile-skills"
                label="Kinds of work you're good at"
                hint="For example Roofing, Gutters or Deck repair. Press Enter after each one. When a customer's project mentions one of these, you rank higher."
                skills={values.skills || []}
                onChange={(next) => handleChange('skills', next)}
              />
            )}

            {user.email && user.phone ? (
              <p className="muted">
                Your name, email and phone come from your account ({user.email}) and cannot be changed here.
              </p>
            ) : (
              <div className="filter-row">
                <div className="field">
                  <label htmlFor="profile-email">Email</label>
                  <input {...fieldProps('email')} type="email" autoComplete="email" readOnly={Boolean(user.email)} />
                  {fieldError('email')}
                </div>

                <div className="field">
                  <label htmlFor="profile-phone">Phone</label>
                  <input {...fieldProps('phone')} type="tel" autoComplete="tel" readOnly={Boolean(user.phone)} />
                  {fieldError('phone')}
                </div>
              </div>
            )}

            <div className="field">
              <label htmlFor="profile-about">
                {isContractor ? 'About your business' : 'What work are you looking to get done?'}
              </label>
              <textarea {...fieldProps('about')} rows="4" />
              <p className={`char-count${(values.about || '').length > ABOUT_LIMIT ? ' is-over' : ''}`}>
                {(values.about || '').length} / {ABOUT_LIMIT}
              </p>
              {fieldError('about')}
            </div>

            {formError && <p className="form-error" role="alert">{formError}</p>}

            <div className="actions actions-inline">
              <button type="submit" className="btn btn-primary" disabled={saving}>
                {saving ? 'Saving...' : 'Save profile'}
              </button>
              <button type="button" className="btn btn-secondary" onClick={cancelEditing} disabled={saving}>
                Cancel
              </button>
            </div>
          </form>
        )}
      </section>

      {isContractor && (
        <section className="card" aria-labelledby="profile-photos-heading">
          <h2 id="profile-photos-heading">Photos of your work</h2>
          <p className="muted">
            Up to 5. Customers see these on your match card. JPEG, PNG or WebP, 5 MB or smaller each.
          </p>

          {photoMessage && <p className="form-success" role="status">{photoMessage}</p>}
          {photoError && <p className="form-error" role="alert">{photoError}</p>}

          {photoIds.length > 0 ? (
            <ul className="profile-photos">
              {photoIds.map((id, index) => {
                const src = `${API_BASE}/api/work-photos/${id}`;
                const alt = `Your work photo ${index + 1}`;
                return (
                  <li className="profile-photo" key={id}>
                    <button
                      type="button"
                      className="work-photo-button"
                      onClick={() => setLightbox({ src, alt })}
                      aria-label={`Enlarge ${alt}`}
                    >
                      <img className="work-photo-img" src={src} alt={alt} />
                    </button>
                    <button
                      type="button"
                      className="profile-photo-remove"
                      disabled={photoBusy}
                      onClick={() => removePhoto(id)}
                    >
                      Remove
                    </button>
                  </li>
                );
              })}
            </ul>
          ) : (
            <p className="muted">You have not added any work photos yet.</p>
          )}

          {photoIds.length < 5 && (
            <div className="actions actions-inline">
              <button
                type="button"
                className="btn btn-secondary btn-small"
                disabled={photoBusy}
                onClick={() => fileInputRef.current?.click()}
              >
                {photoBusy ? 'Working...' : 'Add photos'}
              </button>
              <input
                ref={fileInputRef}
                type="file"
                accept="image/jpeg,image/png,image/webp"
                multiple
                hidden
                onChange={(event) => { addPhotos(event.target.files); event.target.value = ''; }}
              />
            </div>
          )}
        </section>
      )}

      <DeleteAccount user={user} />

      {lightbox && <Lightbox src={lightbox.src} alt={lightbox.alt} onClose={() => setLightbox(null)} />}
    </AppShell>
  );
}

export default Profile;
