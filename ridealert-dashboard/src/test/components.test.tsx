import { describe, expect, it, vi } from 'vitest';
import '@testing-library/jest-dom/vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { ApiError } from '../lib/apiClient';
import AddDriver from '../features/dashboard/AddDriver';
import { NavigateButton } from '../components/NavigateButton';
import { EmptyState } from '../components/EmptyState';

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
});
