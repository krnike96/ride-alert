import { describe, expect, it, vi } from 'vitest';
import '@testing-library/jest-dom/vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { ApiError } from '../lib/apiClient';
import AddDriver from '../features/dashboard/AddDriver';
import AnalyticsPage from '../features/dashboard/AnalyticsPage';
import SettingsPage from '../features/settings/SettingsPage';
import { NavigateButton } from '../components/NavigateButton';
import { EmptyState } from '../components/EmptyState';
import { LiveIndicator, SeverityBadge, StatusBadge } from '../components/ui';

vi.mock('../services/driversApi', () => ({
  createDriver: vi.fn().mockRejectedValue(
    new ApiError({
      status: 409,
      code: 'CONFLICT',
      title: 'Conflict',
      detail: 'Driver employee code already exists in this company.',
    })
  ),
}));

vi.mock('../services/fleetApi', () => ({
  getFleetIncidents: vi.fn().mockResolvedValue({
    content: [],
    page: 0,
    size: 100,
    totalElements: 0,
    totalPages: 0,
    first: true,
    last: true,
  }),
  runRetention: vi.fn().mockResolvedValue({
    retentionDays: 90,
    cutoff: '2026-09-28T00:00:00Z',
    deletedEvents: 4,
  }),
}));

vi.mock('../contexts/authContextStore', () => ({
  useAuth: () => ({
    session: {
      userId: 'u-1',
      companyId: 'comp-123',
      role: 'OPERATOR',
      handle: 'ops-user',
    },
  }),
}));

describe('Dashboard components', () => {
  it('AddDriver surfaces backend RFC 7807 error details', async () => {
    render(<AddDriver />);
    fireEvent.change(screen.getByLabelText(/Employee Code/i), { target: { value: 'DRV-9' } });
    fireEvent.change(screen.getByLabelText(/Initial Driver PIN/i), { target: { value: '1234' } });
    fireEvent.change(screen.getByLabelText(/Full Name/i), { target: { value: 'Test Driver' } });
    fireEvent.click(screen.getByRole('button', { name: /Register Driver/i }));

    await waitFor(() => {
      expect(screen.getByText(/Driver employee code already exists in this company/i)).toBeInTheDocument();
    });
  });

  it('NavigateButton renders nothing when coordinates are missing', () => {
    const { container } = render(<NavigateButton latitude={null} longitude={73.8} />);
    expect(container.firstChild).toBeNull();
  });

  it('EmptyState renders the provided message', () => {
    render(<EmptyState message="No fatigue events recorded for this date." />);
    expect(screen.getByText('No fatigue events recorded for this date.')).toBeInTheDocument();
  });

  it('renders StatusBadge, SeverityBadge, and LiveIndicator states', () => {
    render(
      <div>
        <StatusBadge tone="amber">Pending</StatusBadge>
        <SeverityBadge level="CRITICAL" />
        <SeverityBadge level="WARNING" />
        <LiveIndicator status="CONNECTED" />
        <LiveIndicator status="DISCONNECTED" />
      </div>
    );

    expect(screen.getByText('Pending')).toBeInTheDocument();
    expect(screen.getByText('Critical')).toBeInTheDocument();
    expect(screen.getByText('Warning')).toBeInTheDocument();
    expect(screen.getByText('Live')).toBeInTheDocument();
    expect(screen.getByText('Connection lost')).toBeInTheDocument();
  });

  it('SettingsPage shows account details and restricts retention for non-admins', () => {
    const onToggleTheme = vi.fn();
    render(<SettingsPage theme="light" onToggleTheme={onToggleTheme} />);

    expect(screen.getByText('ops-user')).toBeInTheDocument();
    expect(screen.getByText('comp-123')).toBeInTheDocument();
    expect(screen.getByText(/requires an Admin account/i)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Run retention cleanup/i })).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Dark/i }));
    expect(onToggleTheme).toHaveBeenCalledTimes(1);
  });

  it('AnalyticsPage displays honest empty state when no incidents exist', async () => {
    render(<AnalyticsPage />);

    await waitFor(() => {
      expect(screen.getByText('No events in selected range')).toBeInTheDocument();
    });
  });
});
