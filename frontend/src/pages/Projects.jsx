import { useEffect, useState } from 'react';
import { useLocation, useNavigate, Link } from 'react-router-dom';
import AppShell from '../components/AppShell';

function Projects() {
  const { state } = useLocation();
  const navigate = useNavigate();
  const user = state?.user;

  const [projects, setProjects] = useState([]);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);

  const customerId = user?.role === 'customer' ? user.id : null;

  useEffect(() => {
    if (!customerId) return undefined;

    let active = true;

    const load = async () => {
      try {
        const response = await fetch(`http://localhost:8080/api/project-requests?customerId=${customerId}`);
        const body = await response.json();
        if (!active) return;
        if (response.ok) {
          setProjects(body);
        } else {
          setError(body.message || 'Your project requests could not be loaded.');
        }
      } catch {
        if (active) setError('Could not reach the server. Make sure the backend is running on port 8080.');
      } finally {
        if (active) setLoading(false);
      }
    };

    load();
    return () => { active = false; };
  }, [customerId]);

  if (!user || user.role !== 'customer') {
    return (
      <main className="page">
        <div className="card">
          <h1>Customers only</h1>
          <p className="lede">Log in as a customer to see your project requests.</p>
          <Link to="/login/customer">Customer login</Link>
        </div>
      </main>
    );
  }

  return (
    <AppShell
      user={user}
      title="My projects"
      lede={projects.length > 0
        ? `${projects.length} project request${projects.length === 1 ? '' : 's'}.`
        : 'Start a project request and contractors can quote on it.'}
    >
      {loading && <p className="empty">Loading your projects...</p>}
      {error && <p className="form-error" role="alert">{error}</p>}

      {!loading && !error && projects.length === 0 && (
        <div className="card">
          <p className="empty">No project requests yet.</p>
        </div>
      )}

      {projects.length > 0 && (
        <div className="card-list">
          {projects.map((project) => (
            <article className="card" key={project.id}>
              <div className="card-head">
                <h2>{project.trade} in {project.location}</h2>
                <span className={`tag tag-${project.status}`}>{project.status}</span>
              </div>

              <p>{project.description}</p>

              <div className="stat-row">
                <div className="stat">
                  <span className="stat-value">{project.quoteCount}</span>
                  <span className="section-label">Quotes received</span>
                </div>
                <div className="stat">
                  <span className="stat-value">{new Date(project.createdAt).toLocaleDateString()}</span>
                  <span className="section-label">Opened</span>
                </div>
              </div>

              <div className="actions actions-inline">
                <button
                  type="button"
                  className="btn btn-secondary"
                  onClick={() => navigate(`/projects/${project.id}/matches`, { state: { user } })}
                >
                  See matches
                </button>
                <button
                  type="button"
                  className="btn btn-secondary"
                  onClick={() => navigate('/quotes', { state: { user } })}
                >
                  See quotes
                </button>
              </div>
            </article>
          ))}
        </div>
      )}

      <div className="actions actions-inline">
        <button
          type="button"
          className="btn btn-primary"
          onClick={() => navigate('/new-project', { state: { user } })}
        >
          New project request
        </button>
      </div>
    </AppShell>
  );
}

export default Projects;
