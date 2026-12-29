import { describe, expect, it } from 'vitest';
import {
  dayRangeToUtcIso,
  formatEnumLabel,
  getLocalDateString,
  isValidCoordinatePair,
  isValidDateString,
} from '../lib/dateUtils';
import { ApiError } from '../lib/apiClient';

describe('dateUtils', () => {
  it('formats local date as YYYY-MM-DD', () => {
    const dt = new Date(2026, 4, 9, 12, 0, 0);
    expect(getLocalDateString(dt)).toBe('2026-05-09');
  });

  it('validates YYYY-MM-DD date strings', () => {
    expect(isValidDateString('2026-12-29')).toBe(true);
    expect(isValidDateString('')).toBe(false);
    expect(isValidDateString('2026-02-30')).toBe(false);
    expect(isValidDateString('not-a-date')).toBe(false);
  });

  it('converts a local day into a valid UTC ISO range covering the same calendar day', () => {
    const { from, to } = dayRangeToUtcIso('2026-12-28');
    const start = new Date(from);
    const end = new Date(to);
    expect(start.getTime()).toBeLessThan(end.getTime());
    expect(start.getHours()).toBe(0);
    expect(start.getMinutes()).toBe(0);
    expect(end.getHours()).toBe(23);
    expect(end.getMinutes()).toBe(59);
  });

  it('handles empty date gracefully without throwing', () => {
    const { from, to } = dayRangeToUtcIso('');
    expect(Number.isNaN(new Date(from).getTime())).toBe(false);
    expect(Number.isNaN(new Date(to).getTime())).toBe(false);
  });

  it('validates finite coordinate bounds and formats enum labels', () => {
    expect(isValidCoordinatePair(18.52, 73.85)).toBe(true);
    expect(isValidCoordinatePair(null, 73.85)).toBe(false);
    expect(isValidCoordinatePair(95, 73.85)).toBe(false);
    expect(isValidCoordinatePair(Number.NaN, 73.85)).toBe(false);
    expect(formatEnumLabel('TWO_WHEELER')).toBe('Two Wheeler');
  });
});

describe('ApiError', () => {
  it('captures RFC 7807 fields cleanly', () => {
    const err = new ApiError({
      status: 409,
      code: 'CONFLICT',
      title: 'Conflict',
      detail: 'Already exists',
      traceId: 'trace-123',
      errors: [{ field: 'employeeCode', message: 'duplicate' }],
    });
    expect(err.status).toBe(409);
    expect(err.code).toBe('CONFLICT');
    expect(err.message).toBe('Already exists');
    expect(err.traceId).toBe('trace-123');
    expect(err.fieldErrors).toHaveLength(1);
  });
});
