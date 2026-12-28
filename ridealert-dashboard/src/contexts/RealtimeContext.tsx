import React, { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { Client, type IMessage } from '@stomp/stompjs';
import { useAuth } from './AuthContext';

export type RealtimeStatus = 'DISCONNECTED' | 'CONNECTING' | 'CONNECTED' | 'RECONNECTING';

export type RealtimeTopic = 'events' | 'trips' | 'alerts';

type Listener = (payload: unknown) => void;

interface RealtimeContextValue {
  status: RealtimeStatus;
  subscribe: (topic: RealtimeTopic, listener: Listener) => () => void;
}

const RealtimeContext = createContext<RealtimeContextValue | null>(null);

const WS_URL = import.meta.env.VITE_WS_URL || 'ws://localhost:8080/ws';

export function RealtimeProvider({ children }: { children: React.ReactNode }) {
  const { accessToken, session } = useAuth();
  const [status, setStatus] = useState<RealtimeStatus>('DISCONNECTED');
  const listenersRef = useRef<Record<RealtimeTopic, Set<Listener>>>({
    events: new Set(),
    trips: new Set(),
    alerts: new Set(),
  });

  const subscribe = useCallback((topic: RealtimeTopic, listener: Listener) => {
    listenersRef.current[topic].add(listener);
    return () => {
      listenersRef.current[topic].delete(listener);
    };
  }, []);

  useEffect(() => {
    if (!accessToken || !session?.companyId) {
      setStatus('DISCONNECTED');
      return;
    }

    setStatus('CONNECTING');
    const dispatch = (topic: RealtimeTopic) => (msg: IMessage) => {
      try {
        const parsed = JSON.parse(msg.body);
        listenersRef.current[topic].forEach((fn) => fn(parsed));
      } catch {
        // Ignore malformed frame payloads
      }
    };

    const client = new Client({
      brokerURL: WS_URL,
      connectHeaders: {
        Authorization: `Bearer ${accessToken}`,
      },
      reconnectDelay: 5000,
      heartbeatIncoming: 15000,
      heartbeatOutgoing: 15000,
      onConnect: () => {
        setStatus('CONNECTED');
        const base = `/topic/companies/${session.companyId}`;
        client.subscribe(`${base}/events`, dispatch('events'));
        client.subscribe(`${base}/trips`, dispatch('trips'));
        client.subscribe(`${base}/alerts`, dispatch('alerts'));
      },
      onWebSocketClose: () => {
        setStatus('RECONNECTING');
      },
      onStompError: () => {
        setStatus('RECONNECTING');
      },
    });

    client.activate();

    return () => {
      void client.deactivate();
      setStatus('DISCONNECTED');
    };
  }, [accessToken, session?.companyId]);

  const value = useMemo(() => ({ status, subscribe }), [status, subscribe]);
  return <RealtimeContext.Provider value={value}>{children}</RealtimeContext.Provider>;
}

export function useRealtime(): RealtimeContextValue {
  const ctx = useContext(RealtimeContext);
  if (!ctx) throw new Error('useRealtime must be used inside RealtimeProvider');
  return ctx;
}
