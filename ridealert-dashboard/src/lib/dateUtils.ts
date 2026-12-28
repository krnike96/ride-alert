export function getLocalDateString(date: Date = new Date()): string {
  const offsetMs = date.getTimezoneOffset() * 60_000;
  return new Date(date.getTime() - offsetMs).toISOString().split('T')[0];
}

export function getBrowserZoneId(): string {
  try {
    return Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC';
  } catch {
    return 'UTC';
  }
}

export function dayRangeToUtcIso(dateStr: string): { from: string; to: string } {
  const [year, month, day] = dateStr.split('-').map(Number);
  const startLocal = new Date(year, month - 1, day, 0, 0, 0, 0);
  const endLocal = new Date(year, month - 1, day, 23, 59, 59, 999);
  return {
    from: startLocal.toISOString(),
    to: endLocal.toISOString(),
  };
}
