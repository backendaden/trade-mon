import { API_BASE } from '../js/api';
import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import NavIcon from './NavIcon';

/**
 * The frame every signed-in page sits in: role-aware sidebar, top bar, tabs.
 *
 * Customers and contractors get different navigation because they do different
 * jobs here. A customer browses and compares; a contractor sends work out and
 * watches what happens to it.
 */

const NAV = {
  customer: [
    { to: '/welcome', label: 'Dashboard', icon: 'dashboard' },
    { to: '/profile', label: 'Profile', icon: 'user' },
    { to: '/contracts', label: 'Contracts', icon: 'contract' },
    { to: '/projects', label: 'My projects', icon: 'folder' },
    { to: '/find-matches', label: 'Matches', icon: 'people' },
    { to: '/match-history', label: 'Match history', icon: 'clock' },
    { to: '/favorites', label: 'Saved', icon: 'bookmark', count: 'favorites' },
    { to: '/quotes', label: 'Quotes', icon: 'receipt', count: 'quotes' },
    { to: '/schedule', label: 'Schedule', icon: 'calendar' },
    { to: '/jobs', label: 'Job status', icon: 'tasks' },
    { to: '/material-estimates', label: 'Past estimates', icon: 'box' },
  ],
  contractor: [
    { to: '/welcome', label: 'Dashboard', icon: 'dashboard' },
    { to: '/profile', label: 'Profile', icon: 'user' },
    { to: '/contracts', label: 'Contracts', icon: 'contract' },
    { to: '/availability', label: 'Availability', icon: 'clock' },
    { to: '/open-projects', label: 'Open projects', icon: 'briefcase' },
    { to: '/submit-quote', label: 'Send a quote', icon: 'send' },
    { to: '/quotes-sent', label: 'Quotes sent', icon: 'receipt', count: 'quotesSent' },
    { to: '/schedule', label: 'Schedule', icon: 'calendar' },
    { to: '/jobs', label: 'Job status', icon: 'tasks' },
    { to: '/jobs/update', label: 'Update job status', icon: 'tasks' },
    { to: '/material-estimate', label: 'New estimate', icon: 'calculator' },
    { to: '/material-estimates', label: 'Past estimates', icon: 'box' },
  ],
};

function AppShell({ user, title, lede, tabs, children }) {
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const [counts, setCounts] = useState({});
  const [logoutError, setLogoutError] = useState('');

  const logout = async () => {
    try {
      const response = await fetch(`${API_BASE}/api/users/logout`, {
        method: 'POST', credentials: 'include', headers: { 'X-Requested-With': 'TradeMon' },
      });
      if (!response.ok) throw new Error('Logout failed');
      navigate('/');
    } catch {
      setLogoutError('Could not log out. Check the server connection and try again.');
    }
  };

  const role = user?.role === 'contractor' ? 'contractor' : 'customer';
  const userId = user?.id;

  useEffect(() => {
    if (!userId) return undefined;

    let active = true;

    const loadCounts = async () => {
      const urls = role === 'customer'
        ? {
          favorites: `${API_BASE}/api/favorites?customerId=${userId}`,
          quotes: `${API_BASE}/api/quotes?customerId=${userId}`,
        }
        : { quotesSent: `${API_BASE}/api/quotes?contractorId=${userId}` };

      const next = {};
      await Promise.all(Object.entries(urls).map(async ([key, url]) => {
        try {
          const response = await fetch(url, { credentials: 'include' });
          if (!response.ok) return;
          const body = await response.json();
          if (Array.isArray(body)) next[key] = body.length;
        } catch {
          // A missing count just hides the badge; the page itself still loads.
        }
      }));

      if (active) setCounts(next);
    };

    loadCounts();
    return () => { active = false; };
  }, [userId, role, pathname]);

  const items = NAV[role];

  return (
    <div className="shell" data-role={role}>
      <aside className="shell-side">
        <Link className="shell-brand" to="/welcome" state={{ user }}>
          <span className="wordmark">TRADE-MON</span>
        </Link>

        <nav className="shell-nav" aria-label="Main">
          {items.map((item) => {
            const current = pathname === item.to;
            const count = counts[item.count];
            return (
              <Link
                key={item.to}
                to={item.to}
                state={{ user }}
                className={`shell-link${current ? ' is-current' : ''}`}
                aria-current={current ? 'page' : undefined}
              >
                <span className="shell-link-label">
                  <NavIcon name={item.icon} />
                  {item.label}
                </span>
                {count > 0 && <span className="shell-count">{count}</span>}
              </Link>
            );
          })}
        </nav>

        <div className="shell-foot">
          <p className="shell-who">
            <span className="shell-who-name">{user?.username}</span>
            <span className="section-label">{role}</span>
          </p>
            <button type="button" className="btn btn-small btn-secondary" onClick={logout}>
            Log out
          </button>
            {logoutError && <p role="alert">{logoutError}</p>}
        </div>
      </aside>

      <div className="shell-main">
        <header className="shell-top">
          <div className="page-head">
            <h1>{title}</h1>
            {lede && <p className="lede">{lede}</p>}
          </div>

          {tabs && tabs.length > 0 && (
            <nav className="shell-tabs" aria-label="Sections">
              {tabs.map((tab) => {
                const current = pathname === tab.to;
                return (
                  <Link
                    key={tab.to}
                    to={tab.to}
                    state={{ user }}
                    className={`shell-tab${current ? ' is-current' : ''}`}
                    aria-current={current ? 'page' : undefined}
                  >
                    {tab.label}
                    {counts[tab.count] > 0 && <span className="shell-count">{counts[tab.count]}</span>}
                  </Link>
                );
              })}
            </nav>
          )}
        </header>

        <div className="shell-body">{children}</div>
      </div>
    </div>
  );
}

export default AppShell;
