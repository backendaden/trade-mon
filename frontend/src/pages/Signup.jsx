import { API_BASE } from '../js/api';
import { useEffect, useRef, useState } from 'react';
import { useParams, useNavigate, Link } from 'react-router-dom';
import AuthLayout from '../components/AuthLayout';
import PasswordField from '../components/PasswordField';
import SkillInput from '../components/SkillInput';
import './Signup.css';

const TRADES = ['General Carpentry', 'Electrical', 'Plumbing', 'HVAC', 'Tiling/Flooring'];

// Same limits the server enforces in WorkPhotoService.
const MAX_PHOTOS = 5;
const MAX_PHOTO_BYTES = 5 * 1024 * 1024;
const BIO_LIMIT = 500;
const PHOTO_TYPES = ['image/jpeg', 'image/png', 'image/webp'];

const COPY = {
  customer: {
    title: 'Create a customer account',
    lede: 'Post a project and get matched with contractors near you.',
    zipHint: 'Used to find contractors close to you.',
  },
  contractor: {
    title: 'Create a contractor account',
    lede: 'Customers find you by your trade and the ZIP code you work in.',
    zipHint: 'The area you work in. Customers near this ZIP code see you first.',
  },
};

const EMPTY_FORM = {
  firstName: '',
  lastName: '',
  username: '',
  email: '',
  phone: '',
  password: '',
  serviceArea: '',
  trade: TRADES[0],
  experienceYears: '',
  licenseNumber: '',
  insuranceCompany: '',
  insurancePolicy: '',
  businessRegistration: '',
  bio: '',
};

function Signup() {
  const { role } = useParams();
  const navigate = useNavigate();
  const copy = COPY[role] || COPY.customer;
  const isContractor = role === 'contractor';

  const [form, setForm] = useState(EMPTY_FORM);
  const [skills, setSkills] = useState([]);
  const [photos, setPhotos] = useState([]);
  const [photoError, setPhotoError] = useState('');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const photoInput = useRef(null);
  const photosRef = useRef(photos);

  useEffect(() => {
    photosRef.current = photos;
  }, [photos]);

  // Free the preview URLs when the page goes away.
  useEffect(() => () => {
    photosRef.current.forEach((photo) => URL.revokeObjectURL(photo.preview));
  }, []);

  // One handler for every text field: the input's name is the form key.
  const handleFieldChange = (e) => {
    const { name, value } = e.target;
    setForm((current) => ({ ...current, [name]: value }));
  };

  const handlePhotosChosen = (e) => {
    const chosen = Array.from(e.target.files || []);
    e.target.value = '';
    setPhotoError('');

    const room = MAX_PHOTOS - photos.length;
    if (chosen.length > room) {
      setPhotoError(`You can add ${MAX_PHOTOS} photos in total. Pick ${room === 0 ? 'none' : `up to ${room}`} more.`);
      return;
    }
    const wrongType = chosen.find((file) => !PHOTO_TYPES.includes(file.type));
    if (wrongType) {
      setPhotoError(`"${wrongType.name}" is not a JPEG, PNG or WebP image.`);
      return;
    }
    const tooBig = chosen.find((file) => file.size > MAX_PHOTO_BYTES);
    if (tooBig) {
      setPhotoError(`"${tooBig.name}" is larger than 5 MB. Pick a smaller photo or resize it.`);
      return;
    }

    const added = chosen.map((file) => ({
      key: `${file.name}-${file.size}-${file.lastModified}`,
      file,
      preview: URL.createObjectURL(file),
    }));
    setPhotos((current) => [...current, ...added]);
  };

  const handleAddPhotosClick = () => {
    photoInput.current?.click();
  };

  const handleRemovePhoto = (e) => {
    const key = e.currentTarget.dataset.key;
    setPhotos((current) => {
      const removed = current.find((photo) => photo.key === key);
      if (removed) URL.revokeObjectURL(removed.preview);
      return current.filter((photo) => photo.key !== key);
    });
    setPhotoError('');
  };

  const buildPayload = () => {
    const payload = {
      firstName: form.firstName,
      lastName: form.lastName,
      username: form.username,
      email: form.email,
      phone: form.phone,
      password: form.password,
      role,
      serviceArea: form.serviceArea,
    };
    if (isContractor) {
      payload.trade = form.trade;
      payload.experienceYears = form.experienceYears ? parseInt(form.experienceYears, 10) : 0;
      payload.licenseNumber = form.licenseNumber;
      payload.insuranceCompany = form.insuranceCompany;
      payload.insurancePolicy = form.insurancePolicy;
      payload.businessRegistration = form.businessRegistration;
      payload.skills = skills;
      payload.bio = form.bio;
    }
    return payload;
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');

    // Sent as multipart: the account as JSON, plus any work photos.
    const body = new FormData();
    body.append('account', new Blob([JSON.stringify(buildPayload())], { type: 'application/json' }));
    if (isContractor) {
      photos.forEach((photo) => body.append('photos', photo.file));
    }

    setSubmitting(true);
    try {
      const response = await fetch(`${API_BASE}/api/users/signup`, {
        method: 'POST',
        credentials: 'include',
        headers: { 'X-Requested-With': 'TradeMon' },
        body,
      });

      if (response.ok) {
        const user = await response.json();
        navigate('/welcome', { state: { user } });
      } else {
        const result = await response.json().catch(() => ({}));
        setError(result.message || 'Your account could not be created. Check the form and try again.');
      }
    } catch {
      setError('Could not reach the server. Check the backend connection and try again.');
    } finally {
      setSubmitting(false);
    }
  };

  const footer = (
    <>
      <p className="auth-divider">Already have an account?</p>
      <Link id="signup-login" className="btn btn-secondary btn-full" to={`/login/${role}`}>
        Log in
      </Link>
    </>
  );

  return (
    <AuthLayout role={role} mode="signup" title={copy.title} lede={copy.lede} footer={footer}>
      <form id="signup-form" className="form" onSubmit={handleSubmit} noValidate>
        <fieldset className="signup-group">
          <legend className="section-label">About you</legend>

          <div className="signup-pair signup-pair--even">
            <div className="field">
              <label htmlFor="firstName" className="field-label">First name</label>
              <input
                id="firstName"
                name="firstName"
                className="field-input"
                autoComplete="given-name"
                aria-describedby="name-hint"
                value={form.firstName}
                onChange={handleFieldChange}
              />
            </div>
            <div className="field">
              <label htmlFor="lastName" className="field-label">Last name</label>
              <input
                id="lastName"
                name="lastName"
                className="field-input"
                autoComplete="family-name"
                aria-describedby="name-hint"
                value={form.lastName}
                onChange={handleFieldChange}
              />
            </div>
          </div>
          <p id="name-hint" className="field-hint">
            As on your ID. Contracts use your full name to confirm they're with you.
          </p>

          <div className="field">
            <label htmlFor="email" className="field-label">Email</label>
            <input
              id="email"
              name="email"
              type="email"
              className="field-input"
              autoComplete="email"
              value={form.email}
              onChange={handleFieldChange}
            />
          </div>

          <div className="field">
            <label htmlFor="phone" className="field-label">Phone number</label>
            <input
              id="phone"
              name="phone"
              type="tel"
              className="field-input"
              autoComplete="tel"
              aria-describedby="phone-hint"
              value={form.phone}
              onChange={handleFieldChange}
            />
            <p id="phone-hint" className="field-hint">10 digits, for example 412-555-0134.</p>
          </div>

          <div className="field">
            <label htmlFor="username" className="field-label">Username</label>
            <input
              id="username"
              name="username"
              className="field-input"
              autoComplete="username"
              aria-describedby="username-hint"
              value={form.username}
              onChange={handleFieldChange}
            />
            <p id="username-hint" className="field-hint">
              You can log in with this or your email. Letters, numbers, dots, dashes and underscores.
            </p>
          </div>

          <PasswordField
            id="password"
            name="password"
            label="Password"
            autoComplete="new-password"
            hint="At least 8 characters."
            value={form.password}
            onChange={handleFieldChange}
          />

          <div className="field">
            <label htmlFor="serviceArea" className="field-label">ZIP code</label>
            <input
              id="serviceArea"
              name="serviceArea"
              className="field-input"
              inputMode="numeric"
              autoComplete="postal-code"
              aria-describedby="serviceArea-hint"
              value={form.serviceArea}
              onChange={handleFieldChange}
            />
            <p id="serviceArea-hint" className="field-hint">{copy.zipHint}</p>
          </div>
        </fieldset>

        {isContractor && (
          <>
            <fieldset className="signup-group">
              <legend className="section-label">Your work</legend>

              <div className="field">
                <label htmlFor="trade" className="field-label">Trade</label>
                <select
                  id="trade"
                  name="trade"
                  className="field-input"
                  aria-describedby="trade-hint"
                  value={form.trade}
                  onChange={handleFieldChange}
                >
                  {TRADES.map((t) => (
                    <option key={t} value={t}>{t}</option>
                  ))}
                </select>
                <p id="trade-hint" className="field-hint">You will see open projects in this trade.</p>
              </div>

              <div className="field">
                <label htmlFor="experienceYears" className="field-label">Years of experience</label>
                <input
                  id="experienceYears"
                  name="experienceYears"
                  className="field-input"
                  inputMode="numeric"
                  aria-describedby="experienceYears-hint"
                  value={form.experienceYears}
                  onChange={handleFieldChange}
                />
                <p id="experienceYears-hint" className="field-hint">
                  Counts toward your match score, up to 20 years.
                </p>
              </div>

              <SkillInput
                id="skills"
                label="Kinds of work you're good at (optional)"
                hint="For example Roofing, Gutters or Deck repair. Press Enter after each one. When a customer's project mentions one of these, you rank higher."
                skills={skills}
                onChange={setSkills}
              />

              <div className="field">
                <label htmlFor="bio" className="field-label">About your work (optional)</label>
                <textarea
                  id="bio"
                  name="bio"
                  className="field-input"
                  rows="4"
                  aria-describedby="bio-hint"
                  value={form.bio}
                  onChange={handleFieldChange}
                />
                <p id="bio-hint" className="field-hint">
                  The jobs you do most. Words that match a customer's project also help you rank higher.
                  {' '}{form.bio.length} / {BIO_LIMIT}
                </p>
              </div>
            </fieldset>

            <fieldset className="signup-group signup-trust">
              <legend className="section-label">Build trust with customers (optional)</legend>
              <p className="muted signup-trust-note">
                Customers see which of these you added. TRADE-MON does not check them, so they show as
                "provided", not "verified". You can skip this and sign up now.
              </p>

              <div className="field">
                <label htmlFor="licenseNumber" className="field-label">License number</label>
                <input
                  id="licenseNumber"
                  name="licenseNumber"
                  className="field-input"
                  value={form.licenseNumber}
                  onChange={handleFieldChange}
                />
              </div>

              <div className="signup-pair">
                <div className="field">
                  <label htmlFor="insuranceCompany" className="field-label">Insurance company</label>
                  <input
                    id="insuranceCompany"
                    name="insuranceCompany"
                    className="field-input"
                    value={form.insuranceCompany}
                    onChange={handleFieldChange}
                  />
                </div>
                <div className="field">
                  <label htmlFor="insurancePolicy" className="field-label">Policy number</label>
                  <input
                    id="insurancePolicy"
                    name="insurancePolicy"
                    className="field-input"
                    value={form.insurancePolicy}
                    onChange={handleFieldChange}
                  />
                </div>
              </div>

              <div className="field">
                <label htmlFor="businessRegistration" className="field-label">Business registration number</label>
                <input
                  id="businessRegistration"
                  name="businessRegistration"
                  className="field-input"
                  value={form.businessRegistration}
                  onChange={handleFieldChange}
                />
              </div>

              <div className="field photo-field">
                <span id="photos-label" className="field-label">Photos of past work</span>
                <p id="photos-hint" className="field-hint">
                  Up to {MAX_PHOTOS} JPEG, PNG or WebP photos, 5 MB each. {photos.length} of {MAX_PHOTOS} added.
                </p>

                {photos.length > 0 && (
                  <ul className="photo-grid" aria-labelledby="photos-label">
                    {photos.map((photo) => (
                      <li key={photo.key} className="photo-item">
                        <img className="photo-thumb" src={photo.preview} alt={photo.file.name} />
                        <button
                          type="button"
                          className="photo-remove"
                          data-key={photo.key}
                          aria-label={`Remove ${photo.file.name}`}
                          onClick={handleRemovePhoto}
                        >
                          Remove
                        </button>
                      </li>
                    ))}
                  </ul>
                )}

                <input
                  ref={photoInput}
                  id="photos"
                  type="file"
                  className="photo-input"
                  accept={PHOTO_TYPES.join(',')}
                  multiple
                  aria-labelledby="photos-label"
                  aria-describedby="photos-hint"
                  onChange={handlePhotosChosen}
                />
                <button
                  type="button"
                  id="add-photos"
                  className="btn btn-secondary"
                  disabled={photos.length >= MAX_PHOTOS}
                  onClick={handleAddPhotosClick}
                >
                  {photos.length >= MAX_PHOTOS ? 'Photo limit reached' : 'Add photos'}
                </button>
                {photoError && <p className="field-error" role="alert">{photoError}</p>}
              </div>
            </fieldset>
          </>
        )}

        {error && <p id="signup-error" className="form-error" role="alert">{error}</p>}

        <button id="signup-submit" type="submit" className="btn btn-primary btn-full" disabled={submitting}>
          {submitting ? 'Creating account...' : 'Create account'}
        </button>
      </form>
    </AuthLayout>
  );
}

export default Signup;
