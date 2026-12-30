import { useEffect, useState } from 'react';
import { API_ORIGIN } from '../lib/apiClient';

/**
 * Triggers a lightweight health ping on auth screens so a sleeping free-tier
 * backend starts waking up before the user finishes typing credentials.
 */
export function useBackendWakeup(): boolean {
  const [waking, setWaking] = useState(false);

  useEffect(() => {
    const controller = new AbortController();
    let settled = false;

    const showTimer = window.setTimeout(() => {
      if (!settled) setWaking(true);
    }, 2500);

    const abortTimer = window.setTimeout(() => {
      controller.abort();
    }, 75_000);

    fetch(`${API_ORIGIN}/actuator/health`, {
      method: 'GET',
      cache: 'no-store',
      signal: controller.signal,
    })
      .catch(() => {
        // Ignore warmup failures; form submission surfaces real errors.
      })
      .finally(() => {
        settled = true;
        window.clearTimeout(showTimer);
        window.clearTimeout(abortTimer);
        setWaking(false);
      });

    return () => {
      settled = true;
      window.clearTimeout(showTimer);
      window.clearTimeout(abortTimer);
      controller.abort();
    };
  }, []);

  return waking;
}
