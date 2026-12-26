import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ArrowRight, Eye, EyeOff, Lock, Mail, ShieldAlert, Map as MapIcon, Siren, BriefcaseMedical, Ambulance, History } from 'lucide-react';
import { ResQNovaLogo } from '@/components/ResQNovaLogo';
import { api } from '@/services/api';
import { useAppStore } from '@/store/useAppStore';

const DEMO_ROLES = [
  { role: 'dispatcher', label: 'Emergency Dispatcher', email: 'dispatcher@resqnova.demo', dest: '/app' },
  { role: 'rider', label: 'Rider (Mobile Sim)', email: 'rider@resqnova.demo', dest: '/app/rider' },
  { role: 'ambulance_driver', label: 'Ambulance Driver', email: 'driver@resqnova.demo', dest: '/app/ambulances' },
  { role: 'hospital_admin', label: 'Hospital Admin', email: 'hospital@resqnova.demo', dest: '/app/hospitals' },
  { role: 'system_admin', label: 'System Administrator', email: 'admin@resqnova.demo', dest: '/app' },
];

export const LoginPage: React.FC = () => {
  const [email, setEmail] = useState('dispatcher@resqnova.demo');
  const [password, setPassword] = useState('DemoPassword@2027');
  const [showPw, setShowPw] = useState(false);
  const [showDemoOptions, setShowDemoOptions] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const navigate = useNavigate();
  const { setAuth, demoLogin, addToast } = useAppStore();

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    setLoading(true);
    try {
      const { data } = await api.post('/auth/login', { email, password });
      setAuth(data.access_token, data.user);
      addToast('Welcome back', `Signed in as ${data.user.role_display}`, 'success');
      navigate('/app');
    } catch (err: any) {
      setError(err.message || 'Sign in failed');
    } finally {
      setLoading(false);
    }
  };

  const handleDemo = async (role: string, dest: string) => {
    setError('');
    setLoading(true);
    try {
      await demoLogin(role);
      navigate(dest);
    } catch (err: any) {
      setError(err.message || 'Demo login failed');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen flex flex-col bg-white text-[#0B1835]">
      {/* Brand Header matching Command Centre & Android */}
      <header className="h-16 border-b border-[#E2E8F0] px-6 flex items-center justify-between bg-white">
        <Link to="/" className="inline-flex items-center">
          <ResQNovaLogo size={32} showWordmark subtitle="Emergency Coordination" />
        </Link>
        <div className="flex items-center gap-4 text-sm">
          <span className="inline-flex items-center gap-1.5 font-semibold text-[#009D83]">
            <span className="h-2.5 w-2.5 rounded-full bg-[#009D83]" />
            Connected
          </span>
          <span className="hidden sm:inline-flex items-center rounded-md bg-[#FFF0E5] px-2.5 py-1 text-[11px] font-bold text-[#FF7300]">
            DEMO
          </span>
        </div>
      </header>

      <div className="flex-1 flex">
        {/* Subtle Decorative Left Rail matching App Shell */}
        <aside className="hidden md:flex flex-col w-20 border-r border-[#E2E8F0] bg-white py-6 items-center gap-6 text-[10px] font-medium text-[#475569]">
          <div className="flex flex-col items-center gap-1"><MapIcon className="h-5 w-5 text-[#0B1835]" /><span>Map</span></div>
          <div className="flex flex-col items-center gap-1"><Siren className="h-5 w-5 text-[#0B1835]" /><span>Incident</span></div>
          <div className="flex flex-col items-center gap-1"><BriefcaseMedical className="h-5 w-5 text-[#0B1835]" /><span>Hospital</span></div>
          <div className="flex flex-col items-center gap-1"><Ambulance className="h-5 w-5 text-[#0B1835]" /><span>Ambulance</span></div>
          <div className="flex flex-col items-center gap-1"><History className="h-5 w-5 text-[#0B1835]" /><span>History</span></div>
        </aside>

        {/* Main Split Layout */}
        <main className="flex-1 grid lg:grid-cols-12 items-center gap-8 p-6 lg:p-12 max-w-6xl mx-auto w-full">
          {/* Left Illustration Panel */}
          <div className="lg:col-span-7 hidden sm:flex items-center justify-center rounded-3xl bg-[#F4F6F9] border border-[#E2E8F0] overflow-hidden relative aspect-[4/3]">
            <svg viewBox="0 0 600 450" className="w-full h-full" xmlns="http://www.w3.org/2000/svg">
              {/* Soft stylized street map background */}
              <rect width="600" height="450" fill="#F2F5F0" />
              <path d="M 40 0 L 120 450 M 220 0 L 190 450 M 380 0 L 420 450 M 540 0 L 510 450" stroke="#FFFFFF" strokeWidth="14" />
              <path d="M 0 110 L 600 90 M 0 240 L 600 265 M 0 360 L 600 330" stroke="#FFFFFF" strokeWidth="12" />
              <path d="M 0 175 L 600 185 M 290 0 L 340 450" stroke="#FFFFFF" strokeWidth="7" />
              <rect x="60" y="30" width="90" height="50" rx="10" fill="#E6EFE1" />
              <rect x="440" y="290" width="120" height="80" rx="14" fill="#E1EEF7" />
              <rect x="260" y="30" width="80" height="45" rx="8" fill="#E8ECEF" />
              {/* Curved Orange Route Line */}
              <path
                d="M 160 315 C 235 315, 225 220, 295 220 C 350 220, 365 180, 405 145"
                fill="none"
                stroke="#FF7300"
                strokeWidth="5"
                strokeLinecap="round"
              />
              {/* Orange Pin */}
              <g transform="translate(388, 95)">
                <path d="M18 0C8 0 0 8 0 18C0 31 18 48 18 48C18 48 36 31 36 18C36 8 28 0 18 0Z" fill="#FF7300" />
                <circle cx="18" cy="18" r="7" fill="#FFFFFF" />
              </g>
              {/* Stylized Motorcycle Responder Illustration */}
              <g transform="translate(88, 228)">
                {/* Speed lines */}
                <line x1="-58" y1="88" x2="-10" y2="88" stroke="#FF7300" strokeWidth="3.5" strokeLinecap="round" />
                <line x1="-42" y1="102" x2="-4" y2="102" stroke="#FF7300" strokeWidth="3.5" strokeLinecap="round" />
                {/* Wheels */}
                <circle cx="38" cy="96" r="24" fill="none" stroke="#FF7300" strokeWidth="7" />
                <circle cx="38" cy="96" r="9" fill="none" stroke="#FF7300" strokeWidth="3.5" />
                <circle cx="136" cy="96" r="24" fill="none" stroke="#FF7300" strokeWidth="7" />
                <circle cx="136" cy="96" r="9" fill="none" stroke="#FF7300" strokeWidth="3.5" />
                {/* Bike body */}
                <path d="M38 96 L64 60 L114 60 L136 96 M62 60 L82 96 L114 60" fill="none" stroke="#FF7300" strokeWidth="7" strokeLinecap="round" strokeLinejoin="round" />
                <path d="M108 38 L126 38 L114 60" fill="none" stroke="#FF7300" strokeWidth="6" strokeLinecap="round" />
                {/* Medical kit box */}
                <rect x="18" y="34" width="38" height="34" rx="6" fill="#FFFFFF" stroke="#FF7300" strokeWidth="4" />
                <path d="M37 42 V60 M28 51 H46" stroke="#FF7300" strokeWidth="4.5" strokeLinecap="round" />
                {/* Rider torso & helmet */}
                <path d="M62 60 L78 30 L102 38" fill="none" stroke="#FF7300" strokeWidth="9" strokeLinecap="round" strokeLinejoin="round" />
                <circle cx="88" cy="14" r="14" fill="#FFFFFF" stroke="#FF7300" strokeWidth="4.5" />
                <path d="M88 9 L101 12 L99 20 L88 18 Z" fill="#081B3D" />
              </g>
            </svg>
          </div>

          {/* Right Sign-In Column */}
          <div className="lg:col-span-5 space-y-5">
            <div>
              <h1 className="text-3xl font-extrabold tracking-tight text-[#0B1835]">
                Dispatcher sign in
              </h1>
              <p className="text-base text-[#475569] mt-2 leading-relaxed">
                Access the ResQ-Nova command centre to coordinate emergency response.
              </p>
            </div>

            {error && (
              <div className="rounded-xl border border-[#DC1019]/30 bg-[#FEEBEC] p-3 text-xs text-[#DC1019] flex items-center gap-2">
                <ShieldAlert className="h-4 w-4 shrink-0" />
                <span>{error}</span>
              </div>
            )}

            <button
              disabled={loading}
              onClick={() => handleDemo('dispatcher', '/app')}
              className="w-full rounded-xl bg-[#081B3D] hover:bg-[#0B2450] transition-colors py-4 px-6 text-base font-bold text-white flex items-center justify-center gap-3 disabled:opacity-60"
            >
              {loading ? 'Signing in...' : 'Emergency Dispatcher'}
              <ArrowRight className="h-5 w-5" />
            </button>

            <button
              type="button"
              onClick={() => setShowDemoOptions((v) => !v)}
              className="text-sm font-medium text-[#475569] underline underline-offset-4 hover:text-[#0B1835]"
            >
              {showDemoOptions ? 'Hide sign-in options' : 'Demo access'}
            </button>

            {showDemoOptions && (
              <div className="pt-3 border-t border-[#E2E8F0] space-y-4">
                <div className="space-y-1.5">
                  <div className="text-xs font-bold uppercase tracking-wider text-[#475569]">Other demo roles</div>
                  <div className="grid gap-1.5">
                    {DEMO_ROLES.filter((d) => d.role !== 'dispatcher').map((d) => (
                      <button
                        key={d.role}
                        disabled={loading}
                        onClick={() => handleDemo(d.role, d.dest)}
                        className="w-full rounded-xl border border-[#E2E8F0] bg-[#F5F7FA] px-3.5 py-2 text-left hover:border-[#FF7300] transition-colors flex items-center justify-between text-xs font-semibold text-[#0B1835]"
                      >
                        <span>{d.label}</span>
                        <ArrowRight className="h-3.5 w-3.5 text-[#FF7300]" />
                      </button>
                    ))}
                  </div>
                </div>

                <form onSubmit={handleSubmit} className="space-y-3 pt-2 border-t border-[#E2E8F0]">
                  <div className="text-xs font-bold uppercase tracking-wider text-[#475569]">Account login</div>
                  <div className="relative">
                    <Mail className="h-4 w-4 text-[#64748B] absolute left-3 top-1/2 -translate-y-1/2" />
                    <input
                      type="email"
                      required
                      value={email}
                      onChange={(e) => setEmail(e.target.value)}
                      className="w-full rounded-xl border border-[#E2E8F0] bg-white pl-9 pr-3 py-2 text-xs text-[#0B1835] focus:outline-none focus:border-[#081B3D]"
                    />
                  </div>
                  <div className="relative">
                    <Lock className="h-4 w-4 text-[#64748B] absolute left-3 top-1/2 -translate-y-1/2" />
                    <input
                      type={showPw ? 'text' : 'password'}
                      required
                      value={password}
                      onChange={(e) => setPassword(e.target.value)}
                      className="w-full rounded-xl border border-[#E2E8F0] bg-white pl-9 pr-9 py-2 text-xs text-[#0B1835] focus:outline-none focus:border-[#081B3D]"
                    />
                    <button
                      type="button"
                      onClick={() => setShowPw((v) => !v)}
                      className="absolute right-3 top-1/2 -translate-y-1/2 text-[#64748B]"
                    >
                      {showPw ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                    </button>
                  </div>
                  <button
                    type="submit"
                    disabled={loading}
                    className="w-full rounded-xl border border-[#081B3D] py-2 text-xs font-bold text-[#081B3D] hover:bg-[#F5F7FA]"
                  >
                    Sign in with credentials
                  </button>
                  <p className="text-[11px] text-[#64748B]">
                    Need an account? <Link to="/register" className="text-[#FF7300] hover:underline">Register here</Link>
                  </p>
                </form>
              </div>
            )}
          </div>
        </main>
      </div>
    </div>
  );
};
