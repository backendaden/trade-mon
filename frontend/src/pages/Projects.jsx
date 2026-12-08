import { loadPhotos } from '../js/projectPhotos';
import { API_BASE } from '../js/api';
import { useEffect, useState } from 'react';
import { useLocation, useNavigate, Link } from 'react-router-dom';
import AppShell from '../components/AppShell';
import { RoughMaterials, ProjectPhotoSets } from '../components/ProjectExtras';

const TRADES = ['General Carpentry', 'Electrical', 'Plumbing', 'HVAC', 'Tiling/Flooring'];
const HEADERS = { 'Content-Type': 'application/json', 'X-Requested-With': 'TradeMon' };

function Projects() {
  const { state } = useLocation();
  const navigate = useNavigate();
  const user = state?.user;

  const [importing, setImporting] = useState(null);
  const [projects, setProjects] = useState([]);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [editing, setEditing] = useState(null);
  const [notice, setNotice] = useState('');

  const customerId = user?.role === 'customer' ? user.id : null;

  useEffect(() => {
    if (!customerId) return undefined;

    let active = true;

    const load = async () => {
      try {
        const response = await fetch(`${API_BASE}/api/project-requests?customerId=${customerId}`, { credentials: 'include' });
        const body = await response.json();
        if (!active) return;
        if (response.ok) {
          setProjects(body);
        } else {
          setError(body.message || 'Your project requests could not be loaded.');
        }
      } catch {
        if (active) setError('Could not reach the server. Check the backend connection and try again.');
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

  const saveEdit = async (event) => {
    event.preventDefault();
    setError(''); setNotice('');
    try {
      const response = await fetch(`${API_BASE}/api/project-requests/${editing.id}`, {
        method: 'PUT', credentials: 'include', headers: HEADERS,
        body: JSON.stringify({ trade: editing.trade, description: editing.description, location: editing.location }),
      });
      const body = await response.json().catch(() => ({}));
      if (!response.ok) throw new Error(body.message || 'Your changes could not be saved.');
      setProjects((all) => all.map((item) => (item.id === body.id ? body : item)));
      setEditing(null);
      setNotice('Project updated.');
    } catch (failure) {
      setError(failure.message || 'Could not reach the server.');
    }
  };

  const deleteProject = async (project) => {
    if (!window.confirm('Delete this project request? Any quotes and estimates sent for it are deleted too.')) return;
    setError(''); setNotice('');
    try {
      const response = await fetch(`${API_BASE}/api/project-requests/${project.id}`, {
        method: 'DELETE', credentials: 'include', headers: HEADERS,
      });
      const body = await response.json().catch(() => ({}));
      if (!response.ok) throw new Error(body.message || 'That project could not be deleted.');
      setProjects((all) => all.filter((item) => item.id !== project.id));
      setNotice('Project deleted.');
    } catch (failure) {
      setError(failure.message || 'Could not reach the server.');
    }
  };

  const importPhotos = async project => {
    setImporting(project.id); setError('');
    try {
      const response = await fetch(`${API_BASE}/api/project-requests/${project.id}/photos/import`, {
        method: 'POST', credentials: 'include', headers: {'Content-Type':'application/json','X-Requested-With':'TradeMon'},
        body: JSON.stringify(loadPhotos(project.id)),
      });
      const body = await response.json();
      if (!response.ok) throw new Error(body.message || 'Photos could not be imported.');
      setProjects(previous => previous.map(item => item.id === project.id ? body : item));
    } catch (error) { setError(error.message || 'Could not reach the server. Your browser photos are preserved.'); }
    finally { setImporting(null); }
  };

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
      {notice && <p className="status-good" role="status">{notice}</p>}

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

              {editing?.id === project.id ? (
                <form className="form" onSubmit={saveEdit} aria-label="Edit project">
                  <div className="filter-row">
                    <div className="field">
                      <label htmlFor={`edit-trade-${project.id}`}>Trade</label>
                      <select id={`edit-trade-${project.id}`} value={editing.trade}
                        onChange={(e) => setEditing({ ...editing, trade: e.target.value })}>
                        {TRADES.map((t) => <option key={t} value={t}>{t}</option>)}
                      </select>
                    </div>
                    <div className="field">
                      <label htmlFor={`edit-zip-${project.id}`}>ZIP code</label>
                      <input id={`edit-zip-${project.id}`} inputMode="numeric" maxLength="5" value={editing.location}
                        onChange={(e) => setEditing({ ...editing, location: e.target.value })} />
                    </div>
                  </div>
                  <div className="field">
                    <label htmlFor={`edit-desc-${project.id}`}>Description</label>
                    <textarea id={`edit-desc-${project.id}`} rows="3" maxLength="1000" value={editing.description}
                      onChange={(e) => setEditing({ ...editing, description: e.target.value })} />
                  </div>
                  <div className="actions actions-inline">
                    <button type="submit" className="btn btn-primary">Save changes</button>
                    <button type="button" className="btn btn-secondary" onClick={() => setEditing(null)}>Cancel</button>
                  </div>
                </form>
              ) : <p>{project.description}</p>}
              {!project.photos?.length && loadPhotos(project.id).length > 0 && <button className="btn btn-secondary" disabled={importing === project.id} onClick={() => importPhotos(project)}>
                {importing === project.id ? 'Importing photos...' : 'Import photos saved in this browser'}
              </button>}
              <ProjectPhotoSets project={project} goalHeading="How you want it to look" />
              <RoughMaterials project={project} canRequest
                onUpdated={(updated) => setProjects((all) => all.map((item) => (item.id === updated.id ? updated : item)))} />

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
                  onClick={() => navigate('/quotes', { state: { user, projectId: project.id } })}
                >
                  See quotes
                </button>
                {project.status === 'open' && editing?.id !== project.id && (
                  <>
                    <button type="button" className="btn btn-secondary"
                      onClick={() => setEditing({ id: project.id, trade: project.trade, description: project.description, location: project.location })}>
                      Edit
                    </button>
                    <button type="button" className="btn btn-secondary" onClick={() => deleteProject(project)}>
                      Delete
                    </button>
                  </>
                )}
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
