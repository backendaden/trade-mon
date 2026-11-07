import { useEffect, useState } from 'react';

export async function contractRequest(path, body) {
  let response;
  try {
    response = await fetch(`http://localhost:8080/api/contracts${path}`, {
      method: body ? 'POST' : 'GET',
      credentials: 'include',
      ...(body && {
        headers: { 'Content-Type': 'application/json', 'X-Requested-With': 'TradeMon' },
        body: JSON.stringify(body),
      }),
    });
  } catch {
    throw new Error('Could not reach the contract server. Check your connection and try again.');
  }
  const data = await response.json().catch(() => null);
  if (!response.ok || data === null) {
    const error = new Error(data?.message || 'The contract request could not be completed.');
    error.status = response.status;
    throw error;
  }
  return data;
}

export function useContracts(userId) {
  const [result, setResult] = useState(null);
  const [revision, setRevision] = useState(0);
  useEffect(() => {
    if (userId == null) return;
    let active = true;
    contractRequest('').then(rows => {
      const contracts = rows.map(row => ({
        ...row,
        cost: Number(row.cost).toFixed(2),
        startDateLabel: row.startDate,
        endDateLabel: row.endDate,
        terms: row.terms.split(/\r?\n/).map(line => line.trim()).filter(Boolean),
        signature: row.status === 'Signed' ? { name: row.signatureName, date: row.signedAt } : null,
      }));
      if (active) setResult({ userId, contracts });
    }).catch(err => {
      if (active) setResult({ userId, contracts: [], error: err.message });
    });
    return () => { active = false; };
  }, [userId, revision]);
  const current = result?.userId === userId ? result : null;
  return {
    contracts: current?.contracts || [],
    error: current?.error,
    loading: userId != null && !current,
    reload: () => setRevision(previous => previous + 1),
  };
}
