import React, { useEffect, useState } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import {
  Map as MapIcon,
  Siren,
  BriefcaseMedical,
  Ambulance,
  History,
  Menu,
  ChevronDown,
  LogOut,
  Radio,
  Smartphone,
  Cpu,
  FlaskConical,
  BarChart3,
  ScrollText,
  Users,
  Settings,
  LayoutDashboard,
  ChevronRight,
} from 'lucide-react';
import { ResQNovaLogo } from '@/components/ResQNovaLogo';
import { ToastContainer } from '@/components/ui/Primitives';
import { useAppStore } from '@/store/useAppStore';

const PRIMARY_NAV = [
  { to: '/app', label: 'Map', icon: MapIcon, end: true },
  { to: '/app/incidents', label: 'Incident', icon: Siren },
  { to: '/app/hospitals', label: 'Hospital', icon: BriefcaseMedical },
  { to: '/app/ambulances', label: 'Ambulance', icon: Ambulance },
  { to: '/app/alerts', label: 'History', icon: History },
];

const MORE_NAV = [
  { to: '/app/map', label: 'Full Map View', icon: LayoutDashboard },
  { to: '/app/relay', label: 'Relay Visualizer', icon: Radio },
  { to: '/app/rider', label: 'Rider Sim', icon: Smartphone },
  { to: '/app/crash-detection', label: 'ML Model', icon: Cpu },
  { to: '/app/simulator', label: 'Demo Walkthrough', icon: FlaskConical },
  { to: '/app/analytics', label: 'Analytics', icon: BarChart3 },
  { to: '/app/audit-logs', label: 'Audit Logs', icon: ScrollText },
  { to: '/app/users', label: 'Users', icon: Users },
  { to: '/app/settings', label: 'Settings', icon: Settings },
];

export const CommandLayout: React.FC = () => {
  const { user, wsConnected, fetchNotifications, logout, selectedIncidentId } = useAppStore();
  const navigate = useNavigate();
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [moreOpen, setMoreOpen] = useState(false);
  const [userMenuOpen, setUserMenuOpen] = useState(false);

  const navTarget = (base: string) => {
    if (!selectedIncidentId) return base;
    if (base === '/app/incidents' || base === '/app/hospitals' || base === '/app/ambulances') {
      return `${base}?id=${encodeURIComponent(selectedIncidentId)}`;
    }
    return base;
  };

  useEffect(() => {
    fetchNotifications();
  }, [fetchNotifications]);

  const handleLogout = () => {
    setUserMenuOpen(false);
    logout();
    navigate('/login');
  };

  return (
    <div className="min-h-screen flex flex-col bg-[#F5F7FA] text-[#0B1835]">
      {/* Clean White Top Header matching Android Branding */}
      <header className="h-16 shrink-0 border-b border-[#E2E8F0] bg-white px-4 lg:px-6 flex items-center justify-between gap-3 sticky top-0 z-30">
        <div className="flex items-center gap-3">
          <button
            onClick={() => setMobileMenuOpen(true)}
            className="lg:hidden rounded-lg border border-[#E2E8F0] p-2 text-[#0B1835]"
            aria-label="Open menu"
          >
            <Menu className="h-4 w-4" />
          </button>
          <NavLink to="/app" className="inline-flex items-center">
            <ResQNovaLogo size={32} showWordmark subtitle="Emergency Coordination" />
          </NavLink>
        </div>

        <div className="flex items-center gap-4 shrink-0">
          <span className="inline-flex items-center gap-1.5 text-sm font-semibold text-[#009D83]">
            <span className={`h-2.5 w-2.5 rounded-full ${wsConnected ? 'bg-[#009D83]' : 'bg-[#FF7300]'}`} />
            {wsConnected ? 'Connected' : 'API Ready'}
          </span>

          <div className="h-6 w-px bg-[#E2E8F0] hidden sm:block" />

          <div className="relative">
            <button
              onClick={() => setUserMenuOpen((v) => !v)}
              className="inline-flex items-center gap-2 rounded-full border border-transparent hover:border-[#E2E8F0] px-2.5 py-1.5 text-sm font-medium text-[#0B1835]"
            >
              <span className="flex h-7 w-7 items-center justify-center rounded-full border border-[#0B1835] text-xs font-bold">
                {(user?.full_name || 'D').charAt(0).toUpperCase()}
              </span>
              <span className="hidden sm:inline">{user?.role_display || 'Dispatcher'}</span>
              <ChevronDown className="h-4 w-4 text-[#475569]" />
            </button>
            {userMenuOpen && (
              <div className="absolute right-0 mt-1.5 w-52 rounded-xl border border-[#E2E8F0] bg-white shadow-lg p-1.5 z-50 text-xs">
                <div className="px-2.5 py-2 border-b border-[#E2E8F0] mb-1">
                  <div className="font-bold text-[#0B1835] truncate">{user?.full_name || 'Guest Dispatcher'}</div>
                  <div className="text-[11px] text-[#475569]">{user?.email || 'Demo mode active'}</div>
                </div>
                <button
                  onClick={() => {
                    setUserMenuOpen(false);
                    navigate('/app/settings');
                  }}
                  className="w-full text-left px-2.5 py-2 rounded-lg hover:bg-[#F5F7FA] flex items-center gap-2"
                >
                  <Settings className="h-3.5 w-3.5 text-[#475569]" /> Settings
                </button>
                <button
                  onClick={handleLogout}
                  className="w-full text-left px-2.5 py-2 rounded-lg hover:bg-[#FEEBEC] text-[#DC1019] flex items-center gap-2"
                >
                  <LogOut className="h-3.5 w-3.5" /> Sign out
                </button>
              </div>
            )}
          </div>
        </div>
      </header>

      <div className="flex-1 flex min-h-0">
        {/* Clean Narrow Left Rail matching Reference Screenshots */}
        <aside className="hidden lg:flex flex-col w-24 shrink-0 border-r border-[#E2E8F0] bg-white py-3 px-1.5 justify-between">
          <nav className="space-y-1.5">
            {PRIMARY_NAV.map(({ to, label, icon: Icon, end }) => (
              <NavLink
                key={to}
                to={navTarget(to)}
                end={end}
                className={({ isActive }) =>
                  `relative flex flex-col items-center justify-center rounded-xl py-3 px-1 text-[11px] font-semibold transition-colors ${
                    isActive
                      ? 'bg-[#FFF0E5] text-[#FF7300]'
                      : 'text-[#0B1835] hover:bg-[#F5F7FA]'
                  }`
                }
              >
                {({ isActive }) => (
                  <>
                    {isActive && (
                      <span className="absolute left-0 top-2 bottom-2 w-1 rounded-r bg-[#FF7300]" />
                    )}
                    <Icon className={`h-5 w-5 mb-1 ${isActive ? 'text-[#FF7300]' : 'text-[#0B1835]'}`} />
                    <span>{label}</span>
                  </>
                )}
              </NavLink>
            ))}

            <div className="pt-2 border-t border-[#E2E8F0]">
              <button
                onClick={() => setMoreOpen((v) => !v)}
                className="w-full flex flex-col items-center justify-center rounded-xl py-2.5 px-1 text-[10px] font-semibold text-[#475569] hover:bg-[#F5F7FA]"
              >
                <ChevronRight className={`h-4 w-4 mb-0.5 transition-transform ${moreOpen ? 'rotate-90' : ''}`} />
                <span>More</span>
              </button>
              {moreOpen && (
                <div className="mt-1 space-y-0.5">
                  {MORE_NAV.map(({ to, label, icon: Icon }) => (
                    <NavLink
                      key={to}
                      to={to}
                      title={label}
                      className={({ isActive }) =>
                        `flex flex-col items-center rounded-lg py-2 px-1 text-[9px] text-center font-medium ${
                          isActive ? 'bg-[#FFF0E5] text-[#FF7300]' : 'text-[#475569] hover:bg-[#F5F7FA]'
                        }`
                      }
                    >
                      <Icon className="h-3.5 w-3.5 mb-0.5" />
                      <span className="truncate w-full">{label.split(' ')[0]}</span>
                    </NavLink>
                  ))}
                </div>
              )}
            </div>
          </nav>

          <div className="mx-1 rounded-lg bg-[#FFF0E5] px-1.5 py-1.5 text-center text-[9px] font-bold text-[#FF7300] uppercase">
            Demo
          </div>
        </aside>

        {/* Mobile Navigation Drawer */}
        {mobileMenuOpen && (
          <div className="fixed inset-0 z-50 lg:hidden flex">
            <div className="fixed inset-0 bg-[#081B3D]/40" onClick={() => setMobileMenuOpen(false)} />
            <aside className="relative z-10 w-64 max-w-[85vw] bg-white border-r border-[#E2E8F0] flex flex-col">
              <div className="h-16 flex items-center justify-between px-4 border-b border-[#E2E8F0]">
                <ResQNovaLogo size={28} showWordmark />
                <button onClick={() => setMobileMenuOpen(false)} className="text-xs text-[#475569]">Close</button>
              </div>
              <nav className="flex-1 overflow-y-auto px-3 py-3 space-y-1">
                {[...PRIMARY_NAV, ...MORE_NAV].map(({ to, label, icon: Icon }) => (
                  <NavLink
                    key={to}
                    to={navTarget(to)}
                    onClick={() => setMobileMenuOpen(false)}
                    className={({ isActive }) =>
                      `flex items-center gap-3 rounded-xl px-3 py-2.5 text-sm font-medium ${
                        isActive ? 'bg-[#FFF0E5] text-[#FF7300]' : 'text-[#0B1835] hover:bg-[#F5F7FA]'
                      }`
                    }
                  >
                    <Icon className="h-4 w-4" />
                    <span>{label}</span>
                  </NavLink>
                ))}
              </nav>
            </aside>
          </div>
        )}

        {/* Main Content Canvas */}
        <main className="flex-1 p-4 lg:p-6 overflow-x-hidden bg-white">
          <Outlet />
        </main>
      </div>

      <ToastContainer />
    </div>
  );
};
