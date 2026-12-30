import { lazy, Suspense, useEffect, useState, type ReactNode } from 'react';
import { BrowserRouter, Link, Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { Toaster } from 'sonner';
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
  Smartphone,
  Sun,
  Truck,
  UserPlus,
  Users,
  X,
} from 'lucide-react';
import { AuthProvider } from './contexts/AuthContext';
import { useAuth } from './contexts/authContextStore';
import { RealtimeProvider } from './contexts/RealtimeContext';
import { useRealtime } from './contexts/realtimeContextStore';
import { ErrorBoundary } from './components/ErrorBoundary';
import { LiveIndicator, Skeleton } from './components/ui';
import './index.css';

const DashboardOverview = lazy(() => import('./features/dashboard/DashboardOverview'));
const LiveIncidentsPage = lazy(() => import('./features/dashboard/LiveIncidentsPage'));
const DriverOverview = lazy(() => import('./features/dashboard/DriverOverview'));
const DriversList = lazy(() => import('./features/dashboard/DriversList'));
const AddDriver = lazy(() => import('./features/dashboard/AddDriver'));
const EventsList = lazy(() => import('./features/dashboard/EventsList'));
const VehiclesPage = lazy(() => import('./features/dashboard/VehiclesPage'));
const AnalyticsPage = lazy(() => import('./features/dashboard/AnalyticsPage'));
const SettingsPage = lazy(() => import('./features/settings/SettingsPage'));
const GetAppPage = lazy(() => import('./features/app/GetAppPage'));
const AlertsQueue = lazy(() => import('./features/alerts/AlertsQueue'));
const Login = lazy(() => import('./features/auth/Login'));
const Signup = lazy(() => import('./features/auth/Signup'));

type ThemeMode = 'light' | 'dark';

const NAV_GROUPS = [
  {
    label: 'Monitor',
    items: [
      { to: '/', label: 'Overview', icon: LayoutDashboard },
      { to: '/live', label: 'Live Incidents', icon: MapPin },
      { to: '/alerts', label: 'Alert Queue', icon: Bell },
      { to: '/events', label: 'Safety Events', icon: Activity },
      { to: '/analytics', label: 'Analytics', icon: BarChart3 },
    ],
  },
  {
    label: 'Operations',
    items: [
      { to: '/drivers', label: 'Drivers', icon: Users },
      { to: '/vehicles', label: 'Vehicles', icon: Truck },
      { to: '/add-driver', label: 'Add Driver', icon: UserPlus },
    ],
  },
  {
    label: 'System',
    items: [
      { to: '/get-app', label: 'Get App', icon: Smartphone },
      { to: '/settings', label: 'Settings', icon: Settings },
    ],
  },
];

const ALL_NAV_ITEMS = NAV_GROUPS.flatMap((g) => g.items);

function RouteFallback() {
  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
      <Skeleton height={34} width="240px" />
      <div className="ra-kpi-grid">
        <Skeleton height={116} />
        <Skeleton height={116} />
        <Skeleton height={116} />
        <Skeleton height={116} />
      </div>
      <Skeleton height={280} />
    </div>
  );
}

function readStoredTheme(): ThemeMode {
  try {
    return localStorage.getItem('dashboardTheme') === 'dark' ? 'dark' : 'light';
  } catch {
    return 'light';
  }
}

function getInitials(handle: string): string {
  const clean = handle.trim();
  if (!clean) return 'RA';
  const parts = clean.split(/[\s._-]+/).filter(Boolean);
  if (parts.length >= 2) return (parts[0][0] + parts[1][0]).toUpperCase();
  return clean.slice(0, 2).toUpperCase();
}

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

  useEffect(() => {
    if (!mobileOpen) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setMobileOpen(false);
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [mobileOpen]);

  const activeNav = ALL_NAV_ITEMS.find((item) =>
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
            {!collapsed && (
              <div style={{ display: 'flex', flexDirection: 'column', lineHeight: 1.15 }}>
                <span>RideAlert</span>
                <span style={{ fontSize: '11px', fontWeight: 500, color: 'var(--text-sidebar-muted)' }}>
                  Fleet Safety
                </span>
              </div>
            )}
          </Link>
          {mobileOpen && (
            <button
              type="button"
              className="ra-btn ra-btn-ghost ra-btn-icon"
              onClick={() => setMobileOpen(false)}
              aria-label="Close navigation menu"
            >
              <X size={18} />
            </button>
          )}
        </div>

        <nav className="app-nav">
          {NAV_GROUPS.map((group) => (
            <div key={group.label} className="app-nav-group">
              {!collapsed && <div className="app-nav-group-label">{group.label}</div>}
              {group.items.map(({ to, label, icon: Icon }) => {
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
                    <Icon size={17} aria-hidden="true" style={{ flexShrink: 0 }} />
                    {!collapsed && <span>{label}</span>}
                  </Link>
                );
              })}
            </div>
          ))}
        </nav>

        <div className="app-sidebar-footer">
          <button
            type="button"
            className="app-nav-link"
            onClick={() => setCollapsed((prev) => !prev)}
            title={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
          >
            {collapsed ? <PanelLeftOpen size={17} /> : <PanelLeftClose size={17} />}
            {!collapsed && <span>Collapse</span>}
          </button>
          <button
            type="button"
            className="app-nav-link"
            onClick={() => void logout()}
            title={collapsed ? 'Sign out' : undefined}
            aria-label="Sign out"
            style={{ color: 'var(--status-critical-text)' }}
          >
            <LogOut size={17} aria-hidden="true" style={{ flexShrink: 0 }} />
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
              aria-expanded={mobileOpen}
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
              className="ra-btn ra-btn-sm ra-btn-ghost"
              aria-label={`Switch to ${theme === 'light' ? 'dark' : 'light'} theme`}
              title={`Switch to ${theme === 'light' ? 'dark' : 'light'} theme`}
            >
              {theme === 'light' ? <Moon size={15} aria-hidden="true" /> : <Sun size={15} aria-hidden="true" />}
              <span>{theme === 'light' ? 'Dark' : 'Light'}</span>
            </button>
            {session?.handle && (
              <Link
                to="/settings"
                title={session.handle}
                style={{
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: '8px',
                  textDecoration: 'none',
                  padding: '3px 10px 3px 4px',
                  borderRadius: '999px',
                  border: '1px solid var(--border-default)',
                  background: 'var(--bg-surface)',
                  maxWidth: '190px',
                }}
              >
                <span
                  style={{
                    width: '26px',
                    height: '26px',
                    borderRadius: '50%',
                    background: 'var(--color-brand-soft)',
                    color: 'var(--color-brand-text)',
                    fontSize: '11px',
                    fontWeight: 700,
                    display: 'inline-flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    flexShrink: 0,
                  }}
                >
                  {getInitials(session.handle)}
                </span>
                <span
                  style={{
                    fontSize: '12.5px',
                    fontWeight: 500,
                    color: 'var(--text-primary)',
                    overflow: 'hidden',
                    textOverflow: 'ellipsis',
                    whiteSpace: 'nowrap',
                  }}
                >
                  {session.handle}
                </span>
              </Link>
            )}
          </div>
        </header>

        <main className="app-content">
          <ErrorBoundary key={location.pathname}>
            <Suspense fallback={<RouteFallback />}>{children}</Suspense>
          </ErrorBoundary>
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
    <Suspense
      fallback={
        <div style={{ padding: '32px', color: 'var(--text-secondary)' }}>Loading...</div>
      }
    >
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
        <Route path="/get-app" element={<ProtectedRoute theme={theme} onToggleTheme={onToggleTheme}><GetAppPage /></ProtectedRoute>} />
        <Route path="/settings" element={<ProtectedRoute theme={theme} onToggleTheme={onToggleTheme}><SettingsPage theme={theme} onToggleTheme={onToggleTheme} /></ProtectedRoute>} />
        <Route path="*" element={<Navigate to={session ? '/' : '/login'} replace />} />
      </Routes>
    </Suspense>
  );
}

export default function App() {
  const [theme, setTheme] = useState<ThemeMode>(readStoredTheme);

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', theme);
    try {
      localStorage.setItem('dashboardTheme', theme);
    } catch {
      // Ignore storage access errors in restricted browsing contexts.
    }
  }, [theme]);

  const toggleTheme = () => setTheme((prev) => (prev === 'light' ? 'dark' : 'light'));

  return (
    <AuthProvider>
      <RealtimeProvider>
        <BrowserRouter>
          <AppRoutes theme={theme} onToggleTheme={toggleTheme} />
          <Toaster position="bottom-right" richColors theme={theme} />
        </BrowserRouter>
      </RealtimeProvider>
    </AuthProvider>
  );
}
