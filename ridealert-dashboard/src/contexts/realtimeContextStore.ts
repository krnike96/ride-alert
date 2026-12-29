import { createContext, useContext } from 'react';

export type RealtimeStatus = 'DISCONNECTED' | 'CONNECTING' | 'CONNECTED' | 'RECONNECTING';
export type RealtimeTopic = 'events' | 'trips' | 'alerts';
export type RealtimeListener = (payload: unknown) => void;

export interface RealtimeContextValue {
  status: RealtimeStatus;
  subscribe: (topic: RealtimeTopic, listener: RealtimeListener) => () => void;
}

export const RealtimeContext = createContext<RealtimeContextValue | null>(null);

export function useRealtime(): RealtimeContextValue {
  const ctx = useContext(RealtimeContext);
  if (!ctx) throw new Error('useRealtime must be used inside RealtimeProvider');
  return ctx;
}
