import { useCallback, useEffect, useRef, useState } from 'react';
import { describeError, fetchAppInfo, pingBackend } from '../../services/backend';
import type { BackendStatus } from '../../types/backend';

interface InternalState extends BackendStatus {
  loading: boolean;
  refreshing: boolean;
}

const INITIAL_STATE: InternalState = {
  appInfo: null,
  ping: null,
  roundTripMs: null,
  error: null,
  lastCheckedAt: null,
  loading: true,
  refreshing: false,
};

export function useBackendStatus() {
  const [state, setState] = useState<InternalState>(INITIAL_STATE);
  const requestSequence = useRef(0);
  const mounted = useRef(true);

  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);

  const refresh = useCallback(async () => {
    const sequence = ++requestSequence.current;
    setState((previous) => ({
      ...previous,
      loading: previous.appInfo === null,
      refreshing: true,
      error: null,
    }));
    try {
      const appInfo = await fetchAppInfo();
      const startedAt = performance.now();
      const ping = await pingBackend();
      const elapsed = Math.max(0, performance.now() - startedAt);
      if (!mounted.current || sequence !== requestSequence.current) {
        return;
      }
      setState({
        appInfo,
        ping,
        roundTripMs: Math.round(elapsed * 100) / 100,
        error: null,
        lastCheckedAt: Date.now(),
        loading: false,
        refreshing: false,
      });
    } catch (error) {
      if (!mounted.current || sequence !== requestSequence.current) {
        return;
      }
      setState((previous) => ({
        ...previous,
        ping: null,
        roundTripMs: null,
        error: describeError(error),
        loading: false,
        refreshing: false,
      }));
    }
  }, []);

  useEffect(() => {
    void refresh();
  }, [refresh]);

  return { ...state, refresh };
}
