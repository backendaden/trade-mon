import { API_BASE } from '../js/api';
import { useEffect, useState } from 'react';
import { useLocation, useNavigate, Link } from 'react-router-dom';
import AppShell from '../components/AppShell';

/** Open project requests in the contractor's own trade, ready to quote on. */
function OpenProjects() {
  const { state } = useLocation();
  const navigate = useNavigate();
  const user = state?.user;

  const [projects, setProjects] = useState([]);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);

  const contractorId = user?.role === 'contractor' ? user.id : null;

  useEffect(() => {
    if (!contractorId) return undefined;

    let active = true;

    const load = async () => {
      try {
        const response = await fetch(
          `${API_BASE}/api/project-requests?openForContractorId=${contractorId}`,
          { credentials: 'include' }
        );
        const body = await response.json();
        if (!active) return;
        if (response.ok) {
          setProjects(body);
        } else {
          setError(body.message || 'Open projects could not be loaded.');
        }
      } catch {
        if (active) setError('Could not reach the server. Check the backend connection and try again.');
      } finally {
        if (active) setLoading(false);
      }
    };

    load();
    return () => { active = false; };
  }, [contractorId]);

  if (!user || user.role !== 'contractor') {
    return (
      <main className="page">
        <div className="card">
          <h1>Contractors only</h1>
          <p className="lede">Log in as a contractor to see projects you can quote on.</p>
          <Link to="/login/contractor">Contractor login</Link>
        </div>
      </main>
    );
  }

  return (
    <AppShell
      user={user}
      title="Open projects"
      lede={projects.length > 0
        ? `${projects.length} open project${projects.length === 1 ? '' : 's'} in ${user.trade}.`
        : `Project requests in ${user.trade || 'your trade'} show up here.`}
    >
      {loading && <p className="empty">Loading open projects...</p>}
      {error && <p className="form-error" role="alert">{error}</p>}

      {!loading && !error && projects.length === 0 && (
        <div className="card">
          <p className="empty">
            No open projects in your trade right now. Check back later, or send a quote directly to a customer.
          </p>
        </div>
      )}

      {projects.length > 0 && (
        <div className="card-list">
          {projects.map((project) => (
            <article className="card" key={project.id}>
              <div className="card-head">
                <h2>{project.trade} in {project.location}</h2>
                <span className="tag tag-open">open</span>
              </div>

              <p>{project.description}</p>
              {project.photos?.length > 0 && <ul className="work-photos">{project.photos.map((src, index) => <li className="work-photo" key={index}><img className="work-photo-img" src={src} alt={`Project photo ${index + 1}`} /></li>)}</ul>}

              <div className="stat-row">
                <div className="stat">
                  <span className="stat-value">{project.customerUsername}</span>
                  <span className="section-label">Customer</span>
                </div>
                <div className="stat">
                  <span className="stat-value">{project.quoteCount}</span>
                  <span className="section-label">Quotes so far</span>
                </div>
                <div className="stat">
                  <span className="stat-value">{new Date(project.createdAt).toLocaleDateString()}</span>
                  <span className="section-label">Opened</span>
                </div>
              </div>

              <div className="actions actions-inline">
                <button
                  type="button"
                  className="btn btn-primary"
                  onClick={() => navigate(`/submit-quote?project=${project.id}`, { state: { user } })}
                >
                  Quote this project
                </button>
              </div>
            </article>
          ))}
        </div>
      )}
    </AppShell>
  );
}

export default OpenProjects;
