import { describe, expect, it } from 'vitest';
import { ApiError, parseApiError } from '../lib/apiClient';
import { dayRangeToUtcIso, getLocalDateString } from '../lib/dateUtils';

describe('parseApiError', () => {
  it('preserves existing ApiError instances', () => {
    const original = new ApiError({
      status: 409,
      code: 'CONFLICT',
      title: 'Conflict',
      detail: 'Already exists',
      traceId: 'trace-1',
    });
    expect(parseApiError(original)).toBe(original);
  });

  it('wraps unknown errors safely', () => {
    const parsed = parseApiError(new Error('network boom'));
    expect(parsed.status).toBe(0);
    expect(parsed.message).toBe('network boom');
  });
});

describe('dateUtils', () => {
  it('formats local date as YYYY-MM-DD', () => {
    expect(getLocalDateString(new Date(2026, 11, 28, 12, 0))).toBe('2026-12-28');
  });

  it('builds valid UTC ISO day range where to > from', () => {
    const { from, to } = dayRangeToUtcIso('2026-12-28');
    expect(new Date(to).getTime()).toBeGreaterThan(new Date(from).getTime());
    expect(new Date(to).getTime() - new Date(from).getTime()).toBe(86_399_999);
  });
});
