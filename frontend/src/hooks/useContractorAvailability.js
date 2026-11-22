import { useEffect, useState } from 'react';
import { loadAvailability } from '../js/jobs';

/** Abort stale reads on navigation or account changes; never reuse another user's schedule. */
export default function useContractorAvailability(user) {
  const id = user?.role === 'contractor' ? user.id : null;
  const [attempt, setAttempt] = useState(0);
  const [result, setResult] = useState(null);
  useEffect(() => {
    if (id == null) return;
    const controller = new AbortController();
    loadAvailability({ signal: controller.signal }).then(
      (data) => { if (!controller.signal.aborted) setResult({ id, attempt, data, error: '' }); },
      (error) => { if (!controller.signal.aborted) setResult({ id, attempt, data: null, error: error.message }); },
    );
    return () => controller.abort();
  }, [id, attempt]);
  const current = id != null && result?.id === id && result.attempt === attempt;
  return {
    availability: current ? result.data : null,
    error: current ? result.error : '',
    loading: id != null && !current,
    reload: () => setAttempt((value) => value + 1),
  };
}
