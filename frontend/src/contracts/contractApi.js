import { API_BASE } from '../js/api';
/*
 * Every contract request goes through here. The backend knows who is asking
 * from the login session cookie, so each call sends it (credentials) along
 * with the header the backend requires on contract changes.
 */
const CONTRACTS_URL = `${API_BASE}/api/contracts`;

export function contractFetch(path = '', init = {}) {
  return fetch(`${CONTRACTS_URL}${path}`, {
    ...init,
    credentials: 'include',
    headers: { 'X-Requested-With': 'TradeMon', ...init.headers },
  });
}
