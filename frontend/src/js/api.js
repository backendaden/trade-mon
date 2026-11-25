// Set VITE_API_BASE_URL to an empty string for a same-origin deployment.
export const API_BASE = (import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080').replace(/\/$/, '');
