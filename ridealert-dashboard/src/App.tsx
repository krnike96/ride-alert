import { useEffect, useState, type ReactNode } from 'react';
import { BrowserRouter, Link, Navigate, Route, Routes, useLocation } from 'react-router-dom';
import {
  Activity,
  BarChart3,
  Bell,
  LayoutDashboard,
  LogOut,
  MapPin,
  Menu,
  Moon,
  PanelLeftClose,
  PanelLeftOpen,
  Settings,
  Sun,
  Truck,
  UserPlus,
  Users,
  X,
} from 'lucide-react';
import DashboardOverview from './features/dashboard/DashboardOverview';
import LiveIncidentsPage from './features/dashboard/LiveIncidentsPage';
import DriverOverview from './features/dashboard/DriverOverview';
import DriversList from './features/dashboard/DriversList';
import AddDriver from './features/dashboard/AddDriver';
import EventsList from './features/dashboard/EventsList';
import VehiclesPage from './features/dashboard/VehiclesPage';
import AnalyticsPage from './features/dashboard/AnalyticsPage';
import SettingsPage from './features/settings/SettingsPage';
import AlertsQueue from './features/alerts/AlertsQueue';
import Login from './features/auth/Login';
import Signup from './features/auth/Signup';
import { AuthProvider, useAuth } from './contexts/AuthContext';
import { RealtimeProvider, useRealtime } from './contexts/RealtimeContext';
import { ErrorBoundary } from './components/ErrorBoundary';
import { LiveIndicator } from './components/ui';
import './index.css';

type ThemeMode = 'light' | 'dark';

const NAV_ITEMS = [
  { to: '/', label: 'Overview', icon: LayoutDashboard },
  { to: '/live', label: 'Live Incidents', icon: MapPin },
  { to: '/alerts', label: 'Alert Queue', icon: Bell },
  { to: '/events', label: 'Safety Events', icon: Activity },
  { to: '/analytics', label: 'Analytics', icon: BarChart3 },
  { to: '/drivers', label: 'Drivers', icon: Users },
  { to: '/vehicles', label: 'Vehicles', icon: Truck },
  { to: '/add-driver', label: 'Add Driver', icon: UserPlus },
  { to: '/settings', label: 'Settings', icon: Settings },
];

function AppShell({
  children,
  theme,
  onToggleTheme,
}: {
  children: ReactNode;
  theme: ThemeMode;
  onToggleTheme: () => void;
}) {
  const location = useLocation();
  const { session, logout } = useAuth();
  const { status } = useRealtime();
  const [collapsed, setCollapsed] = useState(false);
  const [mobileOpen, setMobileOpen] = useState(false);

  const activeNav = NAV_ITEMS.find((item) =>
    item.to === '/' ? location.pathname === '/' : location.pathname.startsWith(item.to)
  );
  const currentTitle = activeNav?.label ?? (location.pathname.startsWith('/drivers/') ? 'Driver Profile' : 'RideAlert');

  return (
    <div className="app-shell">
      {mobileOpen && (
        <div className="sidebar-overlay" onClick={() => setMobileOpen(false)} aria-hidden="true" />
      )}

      <aside className={`app-sidebar${collapsed ? ' collapsed' : ''}${mobileOpen ? ' open' : ''}`} aria-label="Main navigation">
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: collapsed ? 'center' : 'space-between' }}>
          <Link to="/" className="app-brand" onClick={() => setMobileOpen(false)}>
            <img src="/assets/logo/logo-symbol.svg" alt="RideAlert" className="app-brand-mark" />
            {!collapsed && <span>RideAlert</span>}
          </Link>
          {mobileOpen && (
            <button
              type="button"
              className="ra-btn ra-btn-ghost ra-btn-icon"
              style={{ color: '#F3F5F2' }}
              onClick={() => setMobileOpen(false)}
              aria-label="Close navigation menu"
            >
              <X size={18} />
            </button>
          )}
        </div>

        <nav className="app-nav">
          {NAV_ITEMS.map(({ to, label, icon: Icon }) => {
            const isActive = to === '/' ? location.pathname === '/' : location.pathname.startsWith(to);
            return (
              <Link
                key={to}
                to={to}
                className={`app-nav-link${isActive ? ' active' : ''}`}
                title={collapsed ? label : undefined}
                aria-label={label}
                aria-current={isActive ? 'page' : undefined}
                onClick={() => setMobileOpen(false)}
              >
                <Icon size={18} aria-hidden="true" style={{ flexShrink: 0 }} />
                {!collapsed && <span>{label}</span>}
              </Link>
            );
          })}
        </nav>

        <div className="app-sidebar-footer">
          <button
            type="button"
            className="app-nav-link"
            onClick={() => setCollapsed((prev) => !prev)}
            title={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
          >
            {collapsed ? <PanelLeftOpen size={18} /> : <PanelLeftClose size={18} />}
            {!collapsed && <span>Collapse</span>}
          </button>
          <button
            type="button"
            className="app-nav-link"
            onClick={() => void logout()}
            title={collapsed ? 'Sign out' : undefined}
            aria-label="Sign out"
            style={{ color: '#FFACA8' }}
          >
            <LogOut size={18} aria-hidden="true" style={{ flexShrink: 0 }} />
            {!collapsed && <span>Sign out</span>}
          </button>
        </div>
      </aside>

      <div className="app-main-area">
        <header className="app-topbar">
          <div className="app-topbar-left">
            <button
              type="button"
              className="ra-btn ra-btn-ghost ra-btn-icon mobile-menu-btn"
              onClick={() => setMobileOpen(true)}
              aria-label="Open navigation menu"
            >
              <Menu size={20} />
            </button>
            <span style={{ fontFamily: 'var(--font-display)', fontWeight: 600, fontSize: '15px', color: 'var(--text-primary)' }}>
              {currentTitle}
            </span>
          </div>

          <div className="app-topbar-right">
            <LiveIndicator status={status} />
            <button
              type="button"
              onClick={onToggleTheme}
              className="ra-btn ra-btn-sm"
              aria-label={`Switch to ${theme === 'light' ? 'dark' : 'light'} theme`}
            >
              {theme === 'light' ? <Moon size={14} aria-hidden="true" /> : <Sun size={14} aria-hidden="true" />}
              <span>{theme === 'light' ? 'Dark' : 'Light'}</span>
            </button>
            {session?.handle && (
              <span
                className="mono"
                style={{
                  fontSize: '12px',
                  color: 'var(--text-secondary)',
                  padding: '4px 8px',
                  borderRadius: 'var(--radius-control)',
                  background: 'var(--bg-surface-subtle)',
                  border: '1px solid var(--border-default)',
                }}
              >
                {session.handle}
              </span>
            )}
          </div>
        </header>

        <main className="app-content">
          <ErrorBoundary>{children}</ErrorBoundary>
        </main>
      </div>
    </div>
  );
}

function ProtectedRoute({
  children,
  theme,
  onToggleTheme,
}: {
  children: ReactNode;
  theme: ThemeMode;
  onToggleTheme: () => void;
}) {
  const { session } = useAuth();
  if (!session) {
    return <Navigate to="/login" replace />;
  }
  return (
    <AppShell theme={theme} onToggleTheme={onToggleTheme}>
      {children}
    </AppShell>
  );
}

function AppRoutes({ theme, onToggleTheme }: { theme: ThemeMode; onToggleTheme: () => void }) {
  const { session, initializing } = useAuth();

  if (initializing) {
    return (
      <div
        style={{
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'center',
          minHeight: '100vh',
          color: 'var(--text-secondary)',
          background: 'var(--bg-app)',
        }}
      >
        Restoring session...
      </div>
    );
  }

  return (
    <Routes>
      <Route path="/login" element={session ? <Navigate to="/" replace /> : <Login />} />
      <Route path="/signup" element={session ? <Navigate to="/" replace /> : <Signup />} />
      <Route path="/" element={<ProtectedRoute theme={theme} onToggleTheme={onToggleTheme}><DashboardOverview /></ProtectedRoute>} />
      <Route path="/live" element={<ProtectedRoute theme={theme} onToggleTheme={onToggleTheme}><LiveIncidentsPage /></ProtectedRoute>} />
      <Route path="/alerts" element={<ProtectedRoute theme={theme} onToggleTheme={onToggleTheme}><AlertsQueue /></ProtectedRoute>} />
      <Route path="/drivers" element={<ProtectedRoute theme={theme} onToggleTheme={onToggleTheme}><DriversList /></ProtectedRoute>} />
      <Route path="/drivers/:driverId" element={<ProtectedRoute theme={theme} onToggleTheme={onToggleTheme}><DriverOverview /></ProtectedRoute>} />
      <Route path="/events" element={<ProtectedRoute theme={theme} onToggleTheme={onToggleTheme}><EventsList /></ProtectedRoute>} />
      <Route path="/analytics" element={<ProtectedRoute theme={theme} onToggleTheme={onToggleTheme}><AnalyticsPage /></ProtectedRoute>} />
      <Route path="/vehicles" element={<ProtectedRoute theme={theme} onToggleTheme={onToggleTheme}><VehiclesPage /></ProtectedRoute>} />
      <Route path="/add-driver" element={<ProtectedRoute theme={theme} onToggleTheme={onToggleTheme}><AddDriver /></ProtectedRoute>} />
      <Route path="/settings" element={<ProtectedRoute theme={theme} onToggleTheme={onToggleTheme}><SettingsPage theme={theme} onToggleTheme={onToggleTheme} /></ProtectedRoute>} />
    </Routes>
  );
}

export default function App() {
  const [theme, setTheme] = useState<ThemeMode>(() => {
    const stored = localStorage.getItem('dashboardTheme');
    return stored === 'dark' ? 'dark' : 'light';
  });

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', theme);
    localStorage.setItem('dashboardTheme', theme);
  }, [theme]);

  const toggleTheme = () => setTheme((prev) => (prev === 'light' ? 'dark' : 'light'));

  return (
    <AuthProvider>
      <RealtimeProvider>
        <BrowserRouter>
          <AppRoutes theme={theme} onToggleTheme={toggleTheme} />
        </BrowserRouter>
      </RealtimeProvider>
    </AuthProvider>
  );
}
