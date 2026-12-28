import React from 'react';

interface State {
  hasError: boolean;
}

export class ErrorBoundary extends React.Component<{ children: React.ReactNode }, State> {
  state: State = { hasError: false };

  static getDerivedStateFromError(): State {
    return { hasError: true };
  }

  render() {
    if (this.state.hasError) {
      return (
        <div className="ra-card" style={{ margin: '24px', textAlign: 'center' }}>
          <h2 style={{ marginBottom: '8px' }}>Unable to render this view</h2>
          <p style={{ color: 'var(--text-secondary)', margin: '0 0 16px 0' }}>
            An unexpected display error occurred. Try reloading this section.
          </p>
          <button
            type="button"
            className="ra-btn ra-btn-primary"
            onClick={() => this.setState({ hasError: false })}
          >
            Try Again
          </button>
        </div>
      );
    }
    return this.props.children;
  }
}
