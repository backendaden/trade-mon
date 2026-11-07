import { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import AppShell from '../components/AppShell';
import MatchScore from '../components/MatchScore';
import ContractorComparison from '../components/ContractorComparison';
import MatchBreakdown from '../components/MatchBreakdown';
import { hasNumber, matchCriteria, textValue } from '../components/matchDetails';
import './FindMatches.css';

const TRADES = ['General Carpentry', 'Electrical', 'Plumbing', 'HVAC', 'Tiling/Flooring'];

const CUSTOMER_TABS = [
  { to: '/find-matches', label: 'Matches' },
  { to: '/favorites', label: 'Saved', count: 'favorites' },
  { to: '/quotes', label: 'Quotes', count: 'quotes' },
];

function FindMatches() {
  const { state } = useLocation();
  const navigate = useNavigate();
  const { projectId } = useParams();
  const user = state?.user;
  const isCustomer = user?.role === 'customer';

  const [trade, setTrade] = useState(TRADES[0]);
  const [zip, setZip] = useState('');
  const [results, setResults] = useState([]);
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
  const compareButton = useRef(null);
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
        const response = await fetch(`http://localhost:8080/api/favorites?customerId=${customerId}`);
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
      setResults([]);
      setSearched(false);
      try {
        const [projectResponse, matchResponse] = await Promise.all([
          fetch(`http://localhost:8080/api/project-requests/${projectId}`),
          fetch(`http://localhost:8080/api/project-requests/${projectId}/matches`),
        ]);
        const projectBody = await projectResponse.json();
        const matchBody = await matchResponse.json();
        if (!active) return;

        if (projectResponse.ok) {
          setProject(projectBody);
          setTrade(projectBody.trade);
          setZip(projectBody.location);
        } else {
          setError(projectBody.message || 'That project could not be loaded.');
        }

        if (matchResponse.ok) {
          setResults(matchBody);
          setSearched(true);
        } else {
          setError(matchBody.message || 'Matching could not run for that project.');
        }
      } catch {
        if (active) setError('Could not reach the server. Make sure the backend is running on port 8080.');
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
    setResults([]);
    setSearched(false);

    try {
      const response = await fetch(
        `http://localhost:8080/api/match?trade=${encodeURIComponent(trade)}&zip=${encodeURIComponent(zip)}`
      );

      if (response.ok) {
        const data = await response.json();
        setResults(data);
        setSearched(true);
        setSubmittedIds([]);
      } else {
        setError('That search could not be run. Check the ZIP code and try again.');
      }
    } catch {
      setError('Could not reach the server. Make sure the backend is running on port 8080.');
    } finally {
      setSearching(false);
    }
  };

  const toggleSave = async (contractorId, username) => {
    const alreadySaved = savedIds.includes(contractorId);
    setSavingId(contractorId);
    setSaveError('');

    try {
      const response = await fetch('http://localhost:8080/api/favorites', {
        method: alreadySaved ? 'DELETE' : 'POST',
        headers: { 'Content-Type': 'application/json' },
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
      setSaveError('Could not reach the server. Make sure the backend is running on port 8080.');
    } finally {
      setSavingId(null);
    }
  };

  const handleRate = async (contractorId, stars) => {
    // Use the logged-in customer when the page was reached from the sidebar.
    // Opened directly there is no user in router state, so this falls back to
    // the placeholder id the page shipped with. Both go away once auth exists.
    const ratingCustomerId = user?.id ?? 5;

    try {
      const response = await fetch('http://localhost:8080/api/ratings', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          contractorId,
          customerId: ratingCustomerId,
          stars,
          comment: reviews[contractorId]?.trim() || null,
        }),
      });

      if (response.ok) {
        setSubmittedIds((prev) => [...prev, contractorId]);
      }
    } catch (err) {
      console.error('Rating failed', err);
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

          {error && <p className="form-error" role="alert">{error}</p>}

          <button type="submit" className="btn btn-primary" disabled={searching}>
            {searching ? 'Searching...' : 'Find matches'}
          </button>
        </form>
      </div>

      {saveError && <p className="form-error" role="alert">{saveError}</p>}

      {searched && results.length === 0 && (
        <div className="card">
          <p className="empty">No contractors found for that trade.</p>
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

          <p className="field-hint">Results and overall scores come from the matching service. Ratings may include its neutral default when no reviews exist; review counts are not supplied.</p>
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
                    </div>

                    <dl className="match-meta">
                      <div><dt>Trade</dt><dd>{textValue(r.trade)}</dd></div>
                      <div><dt>Service area</dt><dd>{textValue(r.serviceArea)}</dd></div>
                      {matchCriteria(r).map((criterion) => (
                        <div key={criterion.key}><dt>{criterion.label}</dt><dd>{criterion.value}</dd></div>
                      ))}
                    </dl>
                    <MatchBreakdown contractor={r} />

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
                        {r.workPhotoIds.map((photoId, index) => (
                          <li key={photoId} className="work-photo">
                            <img
                              className="work-photo-img"
                              src={`http://localhost:8080/api/work-photos/${photoId}`}
                              alt={`Past work by ${r.username}, photo ${index + 1}`}
                              loading="lazy"
                            />
                          </li>
                        ))}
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
    </AppShell>
  );
}

export default FindMatches;
