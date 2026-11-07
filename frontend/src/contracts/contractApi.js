/*
 * Every contract request goes through here. The backend knows who is asking
 * from the login session cookie, so each call sends it (credentials) along
 * with the header the backend requires on contract changes.
 */
const CONTRACTS_URL = 'http://localhost:8080/api/contracts';

export function contractFetch(path = '', init = {}) {
  return fetch(`${CONTRACTS_URL}${path}`, {
    ...init,
    credentials: 'include',
    headers: { 'X-Requested-With': 'TradeMon', ...init.headers },
  });
}
