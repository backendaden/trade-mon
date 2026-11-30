import { API_BASE } from '../js/api';
import { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import AppShell from '../components/AppShell';
import Lightbox from '../components/Lightbox';
import MatchScore from '../components/MatchScore';
import ContractorComparison from '../components/ContractorComparison';
import MatchBreakdown from '../components/MatchBreakdown';
import MatchControls from '../components/MatchControls';
import MatchPipeline from '../components/MatchPipeline';
import { hasNumber, matchCriteria, textValue } from '../components/matchDetails';
import { DEFAULT_WEIGHTS, normalizeWeights, rescore, sameWeights } from '../js/matchMath';
import './FindMatches.css';

const TRADES = ['General Carpentry', 'Electrical', 'Plumbing', 'HVAC', 'Tiling/Flooring'];

const CUSTOMER_TABS = [
  { to: '/find-matches', label: 'Matches' },
  { to: '/match-history', label: 'Match history' },
  { to: '/favorites', label: 'Saved', count: 'favorites' },
  { to: '/quotes', label: 'Quotes', count: 'quotes' },
];

/** Runs the matching process on the server. Sends the login cookie so the run can be saved to the user's history. */
async function requestRun({ trade, zip, description, radius, sort, weights }) {
  const params = new URLSearchParams({
    trade, zip, sort,
    wDistance: weights.distance, wSkills: weights.skills, wExperience: weights.experience,
    wRating: weights.rating, wTrack: weights.trackRecord,
  });
  if (description && description.trim()) params.set('description', description.trim());
  if (radius) params.set('radius', radius);

  const response = await fetch(`${API_BASE}/api/match/run?${params}`, {
    credentials: 'include',
    headers: { 'X-Requested-With': 'TradeMon' },
  });
  const body = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(body.message || 'That search could not be run. Check the ZIP code and try again.');
  return body;
}

function FindMatches() {
  const { state } = useLocation();
  const navigate = useNavigate();
  const { projectId } = useParams();
  const user = state?.user;
  const isCustomer = user?.role === 'customer';

  const [trade, setTrade] = useState(TRADES[0]);
  const [zip, setZip] = useState('');
  const [description, setDescription] = useState('');
  const [radius, setRadius] = useState('');
  const [sort, setSort] = useState('score');
  const [weights, setWeights] = useState({ ...DEFAULT_WEIGHTS });
  const [run, setRun] = useState(null);
  const [error, setError] = useState('');
  const [searched, setSearched] = useState(false);
  const [searching, setSearching] = useState(false);
  const [submittedIds, setSubmittedIds] = useState([]);
  const [savedIds, setSavedIds] = useState([]);
  const [savingId, setSavingId] = useState(null);
  const [saveError, setSaveError] = useState('');
  const [project, setProject] = useState(null);
  const [reviews, setReviews] = useState({});
  const [selectedIds, setSelectedIds] = useState([]);
  const [comparing, setComparing] = useState(false);
  const [lightbox, setLightbox] = useState(null);
  const compareButton = useRef(null);
  // The server's scores are re-weighted in the browser as the sliders move, so the ranking updates instantly.
  const skillsUsed = run ? run.skillsUsed : Boolean(description.trim());
  const results = run
    ? rescore(run.results, weights, run.skillsUsed, sort)
    : [];
  const weightsChanged = run ? !sameWeights(normalizeWeights(weights, run.skillsUsed), run.appliedWeights) : false;
  const selectedContractors = results.filter((r) => selectedIds.includes(r.contractorId));

  const toggleSelection = (id) => {
    const nextIds = selectedIds.includes(id)
      ? selectedIds.filter((selectedId) => selectedId !== id) : [...selectedIds, id];
    setSelectedIds(nextIds);
    if (nextIds.length < 2) setComparing(false);
  };

  const customerId = isCustomer ? user.id : null;

  useEffect(() => {
    if (!customerId) return undefined;

    let active = true;

    const loadSaved = async () => {
      try {
        const response = await fetch(`${API_BASE}/api/favorites?customerId=${customerId}`, { credentials: 'include' });
        if (!response.ok) return;
        const data = await response.json();
        if (active) setSavedIds(data.map((item) => item.contractorId));
      } catch {
        // A failed load only leaves the save buttons unmarked; searching still works.
      }
    };

    loadSaved();
    return () => { active = false; };
  }, [customerId]);

  // Project-driven matching: the saved request supplies the trade and location,
  // and the ranking comes from the server rather than from the search box.
  useEffect(() => {
    if (!projectId) return undefined;

    let active = true;

    const loadProject = async () => {
      setSearching(true);
      setSelectedIds([]);
      setComparing(false);
      setRun(null);
      setSearched(false);
      setError('');
      try {
        const projectResponse = await fetch(`${API_BASE}/api/project-requests/${projectId}`);
        const projectBody = await projectResponse.json();
        if (!active) return;

        if (!projectResponse.ok) {
          setError(projectBody.message || 'That project could not be loaded.');
          return;
        }

        setProject(projectBody);
        setTrade(projectBody.trade);
        setZip(projectBody.location);
        setDescription(projectBody.description || '');

        // The saved request supplies the trade, location and description; the ranking comes from the server.
        const result = await requestRun({
          trade: projectBody.trade,
          zip: projectBody.location,
          description: projectBody.description,
          radius: '',
          sort: 'score',
          weights: DEFAULT_WEIGHTS,
        });
        if (!active) return;
        setRun(result);
        setSearched(true);
      } catch (err) {
        if (active) setError(err.message && err.message !== 'Failed to fetch'
          ? err.message
          : 'Could not reach the server. Check the backend connection and try again.');
      } finally {
        if (active) setSearching(false);
      }
    };

    loadProject();
    return () => { active = false; };
  }, [projectId]);

  if (!user) {
    return (
      <main className="page">
        <div className="card">
          <h1>You are signed out</h1>
          <p className="lede">Log in to search for contractors.</p>
          <Link to="/login/customer">Customer login</Link>
        </div>
      </main>
    );
  }

  const handleSearch = async (e) => {
    e.preventDefault();
    setError('');
    setSearching(true);
    setSelectedIds([]);
    setComparing(false);
    setRun(null);
    setSearched(false);

    try {
      const result = await requestRun({ trade, zip, description, radius, sort, weights });
      setRun(result);
      setSearched(true);
      setSubmittedIds([]);
    } catch (err) {
      setError(err.message && err.message !== 'Failed to fetch'
        ? err.message
        : 'Could not reach the server. Check the backend connection and try again.');
    } finally {
      setSearching(false);
    }
  };

  const toggleSave = async (contractorId, username) => {
    const alreadySaved = savedIds.includes(contractorId);
    setSavingId(contractorId);
    setSaveError('');

    try {
      const response = await fetch(`${API_BASE}/api/favorites`, {
        method: alreadySaved ? 'DELETE' : 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json', 'X-Requested-With': 'TradeMon' },
        body: JSON.stringify({ customerId: user.id, contractorId }),
      });
      const body = await response.json();

      if (response.ok) {
        setSavedIds((previous) =>
          alreadySaved ? previous.filter((id) => id !== contractorId) : [...previous, contractorId]);
      } else {
        setSaveError(body.message || `${username} could not be saved. Try again.`);
      }
    } catch {
      setSaveError('Could not reach the server. Check the backend connection and try again.');
    } finally {
      setSavingId(null);
    }
  };

  const handleRate = async (contractorId, stars) => {
    setSaveError('');
    try {
      // The server takes the customer from the login session, so only the contractor, stars and comment are sent.
      const response = await fetch(`${API_BASE}/api/ratings`, {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json', 'X-Requested-With': 'TradeMon' },
        body: JSON.stringify({
          contractorId,
          stars,
          comment: reviews[contractorId]?.trim() || null,
        }),
      });

      if (response.ok) {
        setSubmittedIds((prev) => [...prev, contractorId]);
      } else {
        const body = await response.json().catch(() => ({}));
        setSaveError(body.message || 'Your rating could not be saved. Try again.');
      }
    } catch {
      setSaveError('Could not reach the server. Check the backend connection and try again.');
    }
  };

  return (
    <AppShell
      user={user}
      title={project ? 'Matches for your project' : 'Matches'}
      lede={project
        ? `Ranked for ${project.trade} in ${project.location}.`
        : 'Pick the trade you need and enter your ZIP code.'}
      tabs={isCustomer ? CUSTOMER_TABS : null}
    >
      {project && (
        <section className="band">
          <p className="section-label">Your project request</p>
          <h2>{project.trade} in {project.location}</h2>
          <p>{project.description}</p>
          <div className="actions actions-inline">
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => navigate('/quotes', { state: { user } })}
            >
              See quotes ({project.quoteCount})
            </button>
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => navigate('/projects', { state: { user } })}
            >
              All my projects
            </button>
          </div>
        </section>
      )}

      <div className="card">
        <form className="form" onSubmit={handleSearch}>
          <div className="filter-row">
            <div className="field">
              <label htmlFor="trade">Trade needed</label>
              <select id="trade" value={trade} onChange={(e) => setTrade(e.target.value)}>
                {TRADES.map((t) => (
                  <option key={t} value={t}>{t}</option>
                ))}
              </select>
            </div>

            <div className="field">
              <label htmlFor="zip">Your ZIP code</label>
              <input
                id="zip"
                inputMode="numeric"
                autoComplete="postal-code"
                value={zip}
                onChange={(e) => setZip(e.target.value)}
              />
            </div>
          </div>

          <div className="field">
            <label htmlFor="description">Describe the job (optional)</label>
            <textarea
              id="description"
              rows="3"
              maxLength="1000"
              placeholder="For example: the roof leaks over the kitchen and some shingles are missing"
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              readOnly={Boolean(project)}
            />
            <p className="field-hint">
              {project
                ? 'This comes from your saved project.'
                : 'Skills and bios are compared with these words. Leave it blank to rank on the other criteria only.'}
            </p>
          </div>

          <MatchControls
            weights={weights} onWeights={setWeights}
            radius={radius} onRadius={setRadius}
            sort={sort} onSort={setSort}
            skillsUsed={skillsUsed}
          />

          {error && <p className="form-error" role="alert">{error}</p>}

          <button type="submit" className="btn btn-primary" disabled={searching}>
            {searching ? 'Searching...' : 'Find matches'}
          </button>
        </form>
      </div>

      {saveError && <p className="form-error" role="alert">{saveError}</p>}

      {run && <MatchPipeline run={{ ...run, results }} />}

      {searched && results.length === 0 && (
        <div className="card">
          <p className="empty">
            {run && run.candidates > 0
              ? 'No contractors are inside that radius. Try a wider one.'
              : 'No contractors found for that trade.'}
          </p>
        </div>
      )}

      {results.length > 0 && (
        <>
          <p className="section-label">
            {results.length} contractor{results.length === 1 ? '' : 's'} ranked for {trade}
          </p>

          {isCustomer && (
            <div className="card match-comparison-controls">
              <p id="comparison-help">{results.length < 2
                ? 'At least two contractors are needed to compare. Try another search.'
                : 'Select two or more contractors to compare their matching information.'}</p>
              <p role="status">{selectedContractors.length} selected</p>
              <div className="actions actions-inline">
                <button type="button" className="btn btn-primary" ref={compareButton}
                  disabled={selectedContractors.length < 2 || searching}
                  aria-describedby="comparison-help"
                  onClick={() => setComparing(true)}>
                  Compare selected ({selectedContractors.length})
                </button>
                <button type="button" className="btn btn-secondary"
                  disabled={selectedContractors.length === 0}
                  onClick={() => { setSelectedIds([]); setComparing(false); }}>
                  Clear selection
                </button>
              </div>
            </div>
          )}

          {isCustomer && comparing && selectedContractors.length >= 2 && (
            <ContractorComparison contractors={selectedContractors} onClose={() => {
              setComparing(false);
              compareButton.current?.focus();
            }} />
          )}

          {weightsChanged && (
            <p className="match-preview" role="status">
              Preview with your weights. Press Find matches to run this ranking again and save it.
            </p>
          )}
          <p className="field-hint">Results and scores come from the matching service. Reviews are smoothed so one review cannot swing a score, and credentials are shown but never scored.</p>
          <div className="card-list">
            {results.map((r) => (
              <article className="card" key={r.contractorId}>
                <div className="match-row">
                  <div className="match-main">
                    {isCustomer && (
                      <label className="match-selection">
                        <input type="checkbox" checked={selectedIds.includes(r.contractorId)}
                          disabled={searching || r.contractorId == null}
                          onChange={() => toggleSelection(r.contractorId)} />
                        Select {textValue(r.username)} for comparison
                      </label>
                    )}
                    <div className="match-head">
                      <span className="avatar" aria-hidden="true">{textValue(r.username).charAt(0).toUpperCase()}</span>
                      <h2>{textValue(r.username)}</h2>
                      <span className="rank-badge">Rank {r.rank}</span>
                    </div>
                    <p className="match-explanation">
                      {weightsChanged
                        ? `With your weights: rank ${r.rank}, ${r.matchScore} out of 100.`
                        : r.explanation}
                    </p>

                    <dl className="match-meta">
                      <div><dt>Trade</dt><dd>{textValue(r.trade)}</dd></div>
                      <div><dt>Service area</dt><dd>{textValue(r.serviceArea)}</dd></div>
                      {matchCriteria(r).map((criterion) => (
                        <div key={criterion.key}><dt>{criterion.label}</dt><dd>{criterion.value}</dd></div>
                      ))}
                    </dl>
                    <MatchBreakdown contractor={r} weights={normalizeWeights(weights, run.skillsUsed)} />

                    {r.skills?.length > 0 && (
                      <div className="match-skills">
                        <p className="section-label" id={`skills-${r.contractorId}`}>Good at</p>
                        <ul className="skill-list" aria-labelledby={`skills-${r.contractorId}`}>
                          {r.skills.map((skill) => (
                            <li
                              key={skill}
                              className={`skill-tag${r.matchedSkills?.includes(skill) ? ' is-match' : ''}`}
                            >
                              {skill}
                            </li>
                          ))}
                        </ul>
                        {r.matchedSkills?.length > 0 && (
                          <p className="match-why">Fits your project: {r.matchedSkills.join(', ')}</p>
                        )}
                      </div>
                    )}

                    {(r.licenseProvided || r.insuranceProvided || r.registrationProvided) && (
                      <ul className="credential-list" aria-label="Credentials this contractor provided">
                        {r.licenseProvided && <li className="tag credential">License provided</li>}
                        {r.insuranceProvided && <li className="tag credential">Insurance provided</li>}
                        {r.registrationProvided && <li className="tag credential">Business registered</li>}
                      </ul>
                    )}
                    {(r.licenseProvided || r.insuranceProvided || r.registrationProvided) && (
                      <p className="field-hint">Provided by the contractor. TRADE-MON has not verified these.</p>
                    )}

                    {r.workPhotoIds?.length > 0 && (
                      <ul className="work-photos" aria-label={`Photos of ${r.username}'s past work`}>
                        {r.workPhotoIds.map((photoId, index) => {
                          const src = `${API_BASE}/api/work-photos/${photoId}`;
                          const alt = `Past work by ${r.username}, photo ${index + 1}`;
                          return (
                            <li key={photoId} className="work-photo">
                              <button
                                type="button"
                                className="work-photo-button"
                                onClick={() => setLightbox({ src, alt })}
                                aria-label={`Enlarge ${alt}`}
                              >
                                <img className="work-photo-img" src={src} alt={alt} loading="lazy" />
                              </button>
                            </li>
                          );
                        })}
                      </ul>
                    )}

                    {isCustomer && (
                      <div className="actions actions-inline">
                        <button
                          type="button"
                          className="btn btn-secondary"
                          disabled={savingId === r.contractorId}
                          onClick={() => toggleSave(r.contractorId, r.username)}
                        >
                          {savingId === r.contractorId
                            ? 'Saving...'
                            : savedIds.includes(r.contractorId)
                              ? 'Saved - remove'
                              : 'Save contractor'}
                        </button>
                      </div>
                    )}

                    {submittedIds.includes(r.contractorId) ? (
                      <p className="status-good" role="status">Thanks for rating.</p>
                    ) : (
                      <div className="band">
                        <p className="section-label" id={`rate-${r.contractorId}`}>Rate this contractor</p>

                        <div className="field review-field">
                          <label htmlFor={`review-${r.contractorId}`}>Review (optional)</label>
                          <textarea
                            id={`review-${r.contractorId}`}
                            rows="2"
                            placeholder="What was the work like?"
                            value={reviews[r.contractorId] || ''}
                            onChange={(e) =>
                              setReviews((prev) => ({ ...prev, [r.contractorId]: e.target.value }))}
                          />
                        </div>

                        <div className="rating-row" role="group" aria-labelledby={`rate-${r.contractorId}`}>
                          {[1, 2, 3, 4, 5].map((star) => (
                            <button
                              key={star}
                              type="button"
                              className="btn btn-small btn-secondary"
                              aria-label={`Rate ${star} star${star === 1 ? '' : 's'}`}
                              onClick={() => handleRate(r.contractorId, star)}
                            >
                              {star}
                            </button>
                          ))}
                        </div>
                      </div>
                    )}
                  </div>

                  {hasNumber(r.matchScore)
                    ? <MatchScore score={r.matchScore} />
                    : <p className="field-hint">Overall match score: Not available</p>}
                </div>
              </article>
            ))}
          </div>
        </>
      )}
      {lightbox && <Lightbox src={lightbox.src} alt={lightbox.alt} onClose={() => setLightbox(null)} />}
    </AppShell>
  );
}

export default FindMatches;
