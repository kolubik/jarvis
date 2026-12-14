import {
  Activity,
  Bot,
  Cpu,
  Database,
  Settings,
  Terminal,
  Workflow,
} from 'lucide-react';
import type { JarvisScreen } from '../types/jarvis';

interface NavItem {
  id: JarvisScreen;
  label: string;
  shortLabel: string;
  icon: typeof Cpu;
}

export const NAV_ITEMS: NavItem[] = [
  { id: 'HOME', label: 'Home', shortLabel: 'Core', icon: Cpu },
  { id: 'ASSISTANT', label: 'Assistant', shortLabel: 'Assist', icon: Bot },
  { id: 'MEMORY', label: 'Memory', shortLabel: 'Memory', icon: Database },
  { id: 'TOOLS', label: 'Tools', shortLabel: 'Tools', icon: Terminal },
  { id: 'AUTOMATION', label: 'Automation', shortLabel: 'Auto', icon: Workflow },
  { id: 'ACTIVITY', label: 'Activity', shortLabel: 'Activity', icon: Activity },
  { id: 'SETTINGS', label: 'Settings', shortLabel: 'Settings', icon: Settings },
];

const MOBILE_PRIMARY_IDS: JarvisScreen[] = ['HOME', 'ASSISTANT', 'MEMORY', 'TOOLS', 'SETTINGS'];

interface DesktopSidebarProps {
  currentScreen: JarvisScreen;
  onSelect: (screen: JarvisScreen) => void;
  highContrast: boolean;
}

export function DesktopSidebar({ currentScreen, onSelect, highContrast }: DesktopSidebarProps) {
  return (
    <aside
      aria-label="Primary navigation"
      className={`hidden md:flex md:w-56 md:shrink-0 md:flex-col justify-between bg-[#0b0f16] border-r ${
        highContrast ? 'border-sky-400/60' : 'border-slate-800/90'
      }`}
    >
      <div className="p-4">
        <div className="px-2 py-2 mb-4">
          <span className="text-base font-semibold tracking-tight text-slate-100 whitespace-nowrap">
            J.A.R.V.I.S.
          </span>
        </div>

        <nav className="flex flex-col gap-1">
          {NAV_ITEMS.map((item) => {
            const Icon = item.icon;
            const active = item.id === currentScreen;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => onSelect(item.id)}
                aria-current={active ? 'page' : undefined}
                className={`flex items-center gap-3 px-3 py-2.5 rounded-lg text-sm font-medium transition-colors whitespace-nowrap shrink-0 text-left ${
                  active
                    ? 'bg-cyan-500/15 text-cyan-300 border border-cyan-500/40'
                    : 'text-slate-400 hover:text-slate-100 hover:bg-slate-800/60 border border-transparent'
                }`}
              >
                <Icon className="w-4 h-4 shrink-0" aria-hidden="true" />
                <span>{item.label}</span>
              </button>
            );
          })}
        </nav>
      </div>

      <div className="p-4 border-t border-slate-800/80 text-xs text-slate-400">
        <p className="font-medium text-slate-300">Web Preview Mode</p>
        <p className="mt-0.5 text-slate-500">Simulated local logic only</p>
      </div>
    </aside>
  );
}

interface MobileBottomNavProps {
  currentScreen: JarvisScreen;
  onSelect: (screen: JarvisScreen) => void;
  highContrast: boolean;
}

export function MobileBottomNav({ currentScreen, onSelect, highContrast }: MobileBottomNavProps) {
  const mobileItems = NAV_ITEMS.filter((item) => MOBILE_PRIMARY_IDS.includes(item.id));
  return (
    <nav
      aria-label="Mobile navigation"
      className={`md:hidden shrink-0 h-14 bg-[#0b0f16] border-t flex items-center justify-around px-1 ${
        highContrast ? 'border-sky-400/60' : 'border-slate-800/90'
      }`}
    >
      {mobileItems.map((item) => {
        const Icon = item.icon;
        const active = item.id === currentScreen;
        return (
          <button
            key={item.id}
            type="button"
            onClick={() => onSelect(item.id)}
            aria-current={active ? 'page' : undefined}
            className={`flex flex-col items-center justify-center gap-0.5 px-2.5 py-1.5 rounded-lg min-w-[56px] text-[11px] font-medium transition-colors whitespace-nowrap shrink-0 ${
              active ? 'text-cyan-300 bg-cyan-500/12' : 'text-slate-400 hover:text-slate-200'
            }`}
          >
            <Icon className="w-4 h-4 shrink-0" aria-hidden="true" />
            <span>{item.shortLabel}</span>
          </button>
        );
      })}
    </nav>
  );
}
