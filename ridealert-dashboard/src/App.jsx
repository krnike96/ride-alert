import React, { useState } from 'react';
import { BrowserRouter, Routes, Route, Link, useLocation, Navigate } from 'react-router-dom';
import DashboardOverview from './features/dashboard/DashboardOverview';
import DriverOverview from './features/dashboard/DriverOverview';
import DriversList from './features/dashboard/DriversList';
import AddDriver from './features/dashboard/AddDriver';
import EventsList from './features/dashboard/EventsList';
import AlertsQueue from './features/alerts/AlertsQueue';
import Login from './features/auth/Login';
import Signup from './features/auth/Signup';
import { AuthProvider, useAuth } from './contexts/AuthContext';
import { RealtimeProvider, useRealtime } from './contexts/RealtimeContext';
import { ErrorBoundary } from './components/ErrorBoundary';
import { NeatGradient } from '@firecms/neat';
import './index.css';

const Icons = {
  Dashboard: () => <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round"><rect x="3" y="3" width="7" height="9" rx="1"></rect><rect x="14" y="3" width="7" height="5" rx="1"></rect><rect x="14" y="12" width="7" height="9" rx="1"></rect><rect x="3" y="16" width="7" height="5" rx="1"></rect></svg>,
  Alerts: () => <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round"><path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9"></path><path d="M13.73 21a2 2 0 0 1-3.46 0"></path></svg>,
  Drivers: () => <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round"><path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"></path><circle cx="9" cy="7" r="4"></circle></svg>,
  AddDriver: () => <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round"><path d="M16 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"></path><circle cx="8.5" cy="7" r="4"></circle><line x1="20" y1="8" x2="20" y2="14"></line><line x1="23" y1="11" x2="17" y2="11"></line></svg>,
  Activity: () => <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round"><polyline points="22 12 18 12 15 21 9 3 6 12 2 12"></polyline></svg>,
};

function Layout({ children, onLogout, theme, toggleTheme }) {
  const location = useLocation();
  const [isMobileMenuOpen, setIsMobileMenuOpen] = useState(false);
  const { status } = useRealtime();

  return (
    <div className="dashboard-layout">
      {isMobileMenuOpen && (
        <div className="sidebar-overlay" onClick={() => setIsMobileMenuOpen(false)} />
      )}

      <nav className={`sidebar ${isMobileMenuOpen ? 'open' : ''}`}>
        <div className="logo-container">
          <svg width="32" height="32" viewBox="0 0 24 24" fill="none" stroke="url(#logoGradient)" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <defs>
              <linearGradient id="logoGradient" x1="0%" y1="0%" x2="100%" y2="100%">
                <stop offset="0%" stopColor="#FF5238" />
                <stop offset="100%" stopColor="#FF8A65" />
              </linearGradient>
            </defs>
            <path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"></path>
          </svg>
          RideAlert
        </div>

        <div className="nav-links">
          <Link to="/" className={`nav-link ${location.pathname === '/' ? 'active' : ''}`} onClick={() => setIsMobileMenuOpen(false)}>
            <Icons.Dashboard /> Overview
          </Link>
          <Link to="/alerts" className={`nav-link ${location.pathname === '/alerts' ? 'active' : ''}`} onClick={() => setIsMobileMenuOpen(false)}>
            <Icons.Alerts /> Alert Queue
          </Link>
          <Link to="/drivers" className={`nav-link ${location.pathname === '/drivers' ? 'active' : ''}`} onClick={() => setIsMobileMenuOpen(false)}>
            <Icons.Drivers /> Manage Drivers
          </Link>
          <Link to="/add-driver" className={`nav-link ${location.pathname === '/add-driver' ? 'active' : ''}`} onClick={() => setIsMobileMenuOpen(false)}>
            <Icons.AddDriver /> Add Driver
          </Link>
          <Link to="/events" className={`nav-link ${location.pathname === '/events' ? 'active' : ''}`} onClick={() => setIsMobileMenuOpen(false)}>
            <Icons.Activity /> Fatigue Events
          </Link>
        </div>

        <button
          onClick={onLogout}
          className="nav-link"
          style={{
            marginTop: 'auto',
            border: 'none',
            background: 'transparent',
            cursor: 'pointer',
            width: '100%',
            color: 'var(--accent-coral)',
            fontFamily: 'inherit',
            fontSize: 'inherit',
          }}
        >
          Logout
        </button>
      </nav>

      <div className="main-content-wrapper" style={{ flex: 1, display: 'flex', flexDirection: 'column', height: '100vh', overflow: 'hidden' }}>
        <div className="topbar">
          <button className="mobile-menu-btn" onClick={() => setIsMobileMenuOpen(true)}>
            Menu
          </button>

          <span style={{ fontSize: '0.85rem', color: status === 'CONNECTED' ? 'var(--success-green)' : 'var(--warning-yellow)' }}>
            ● {status === 'CONNECTED' ? 'Live (STOMP)' : status}
          </span>

          <button
            onClick={toggleTheme}
            style={{
              background: 'var(--bg-card)',
              border: '1px solid var(--border-color)',
              color: 'var(--accent-coral)',
              padding: '8px 16px',
              borderRadius: '20px',
              cursor: 'pointer',
              fontWeight: 600,
            }}
          >
            {theme === 'light' ? 'Dark Mode' : 'Light Mode'}
          </button>
        </div>
        <div className="scrollable-content" style={{ flex: 1, overflow: 'auto' }}>
          <ErrorBoundary>{children}</ErrorBoundary>
        </div>
      </div>
    </div>
  );
}

function AppRoutes({ theme, toggleTheme }) {
  const { session, initializing, logout } = useAuth();

  if (initializing) {
    return (
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', minHeight: '100vh' }}>
        Restoring session...
      </div>
    );
  }

  const ProtectedRoute = ({ children }) => {
    if (!session) return <Navigate to="/login" replace />;
    return <Layout onLogout={() => void logout()} theme={theme} toggleTheme={toggleTheme}>{children}</Layout>;
  };

  return (
    <Routes>
      <Route path="/login" element={session ? <Navigate to="/" replace /> : <Login />} />
      <Route path="/signup" element={session ? <Navigate to="/" replace /> : <Signup />} />
      <Route path="/" element={<ProtectedRoute><DashboardOverview /></ProtectedRoute>} />
      <Route path="/alerts" element={<ProtectedRoute><AlertsQueue /></ProtectedRoute>} />
      <Route path="/drivers" element={<ProtectedRoute><DriversList /></ProtectedRoute>} />
      <Route path="/drivers/:driverId" element={<ProtectedRoute><DriverOverview /></ProtectedRoute>} />
      <Route path="/events" element={<ProtectedRoute><EventsList /></ProtectedRoute>} />
      <Route path="/add-driver" element={<ProtectedRoute><AddDriver /></ProtectedRoute>} />
    </Routes>
  );
}

function App() {
  const [theme, setTheme] = React.useState(localStorage.getItem('dashboardTheme') || 'dark');

  React.useEffect(() => {
    const gradient = new NeatGradient({
      ref: document.getElementById('gradient'),
      colors: [
        { color: '#167CB3', enabled: true },
        { color: '#CB9854', enabled: true },
        { color: '#CE96CE', enabled: true },
        { color: '#E0115F', enabled: true },
      ],
      speed: 2.5,
      resolution: 0.4,
      backgroundColor: '#A1A4B7',
      backgroundAlpha: 1,
    });
    return () => {
      if (gradient.destroy) gradient.destroy();
    };
  }, []);

  React.useEffect(() => {
    document.documentElement.setAttribute('data-theme', theme);
    localStorage.setItem('dashboardTheme', theme);
  }, [theme]);

  const toggleTheme = () => setTheme((prev) => (prev === 'light' ? 'dark' : 'light'));

  return (
    <>
      <canvas id="gradient" style={{ position: 'fixed', top: 0, left: 0, width: '100vw', height: '100vh', zIndex: -1, pointerEvents: 'none' }}></canvas>
      <AuthProvider>
        <RealtimeProvider>
          <BrowserRouter>
            <AppRoutes theme={theme} toggleTheme={toggleTheme} />
          </BrowserRouter>
        </RealtimeProvider>
      </AuthProvider>
    </>
  );
}

export default App;
