import { useEffect, useState } from 'react';
import { loadJobs } from '../js/jobs';

export default function useScheduledJobs(user) {
  const id = user?.id;
  const [attempt, setAttempt] = useState(0);
  const [result, setResult] = useState(null);
  useEffect(() => {
    if (id == null) return;
    const controller = new AbortController();
    loadJobs({ signal: controller.signal }).then(
      jobs => { if (!controller.signal.aborted) setResult({ id, attempt, jobs, error: '' }); },
      error => { if (!controller.signal.aborted) setResult({ id, attempt, jobs: [], error: error.message }); },
    );
    return () => controller.abort();
  }, [id, attempt]);
  const current = id != null && result?.id === id && result.attempt === attempt;
  return { jobs: current ? result.jobs : [], loading: id != null && !current,
    error: current ? result.error : '', reload: () => setAttempt(n => n + 1) };
}
