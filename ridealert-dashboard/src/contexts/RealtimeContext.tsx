import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Client, type IMessage } from '@stomp/stompjs';
import { getAccessToken } from '../lib/apiClient';
import { useAuth } from './authContextStore';
import {
  RealtimeContext,
  type RealtimeListener,
  type RealtimeStatus,
  type RealtimeTopic,
} from './realtimeContextStore';

const WS_URL = import.meta.env.VITE_WS_URL || 'ws://localhost:8080/ws';

export function RealtimeProvider({ children }: { children: React.ReactNode }) {
  const { accessToken, session } = useAuth();
  const [connStatus, setConnStatus] = useState<RealtimeStatus>('DISCONNECTED');
  const listenersRef = useRef<Record<RealtimeTopic, Set<RealtimeListener>>>({
    events: new Set(),
    trips: new Set(),
    alerts: new Set(),
  });

  const subscribe = useCallback((topic: RealtimeTopic, listener: RealtimeListener) => {
    listenersRef.current[topic].add(listener);
    return () => {
      listenersRef.current[topic].delete(listener);
    };
  }, []);

  const hasSession = Boolean(accessToken && session?.companyId);
  const companyId = session?.companyId ?? null;

  useEffect(() => {
    if (!hasSession || !companyId) {
      return;
    }

    let active = true;
    const dispatch = (topic: RealtimeTopic) => (msg: IMessage) => {
      if (!active) return;
      try {
        const parsed = JSON.parse(msg.body);
        listenersRef.current[topic].forEach((fn) => fn(parsed));
      } catch {
        // Ignore malformed frame payloads
      }
    };

    const client = new Client({
      brokerURL: WS_URL,
      reconnectDelay: 5000,
      heartbeatIncoming: 15000,
      heartbeatOutgoing: 15000,
      beforeConnect: () => {
        const latestToken = getAccessToken();
        if (latestToken) {
          client.connectHeaders = {
            Authorization: `Bearer ${latestToken}`,
          };
        }
        if (active) {
          setConnStatus('CONNECTING');
        }
      },
      onConnect: () => {
        if (!active) return;
        setConnStatus('CONNECTED');
        const base = `/topic/companies/${companyId}`;
        client.subscribe(`${base}/events`, dispatch('events'));
        client.subscribe(`${base}/trips`, dispatch('trips'));
        client.subscribe(`${base}/alerts`, dispatch('alerts'));
      },
      onWebSocketClose: () => {
        if (active) {
          setConnStatus('RECONNECTING');
        }
      },
      onStompError: () => {
        if (active) {
          setConnStatus('RECONNECTING');
        }
      },
    });

    client.activate();

    return () => {
      active = false;
      void client.deactivate();
      setConnStatus('DISCONNECTED');
    };
  }, [hasSession, companyId]);

  const status: RealtimeStatus = hasSession ? connStatus : 'DISCONNECTED';
  const value = useMemo(() => ({ status, subscribe }), [status, subscribe]);
  return <RealtimeContext.Provider value={value}>{children}</RealtimeContext.Provider>;
}
