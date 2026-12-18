import {
  Boxes,
  CircleUserRound,
  CloudDownload,
  House,
  Info,
  ScrollText,
  Settings2,
} from 'lucide-react';
import type { LucideIcon } from 'lucide-react';
import { BrandMark } from './BrandMark';
import { navigate, type RouteId } from '../app/router';

interface NavEntry {
  id: RouteId;
  label: string;
  caption: string;
  icon: LucideIcon;
  phase: string;
}

export const NAV_ITEMS: readonly NavEntry[] = [
  { id: 'home', label: 'Home', caption: 'Launchpad 与运行状态', icon: House, phase: 'Phase 1' },
  { id: 'accounts', label: 'Accounts', caption: 'Microsoft 账号', icon: CircleUserRound, phase: 'Phase 4' },
  { id: 'versions', label: 'Versions', caption: '版本与游戏实例', icon: Boxes, phase: 'Phase 5' },
  { id: 'downloads', label: 'Downloads', caption: '下载与校验', icon: CloudDownload, phase: 'Phase 5' },
  { id: 'logs', label: 'Logs', caption: '日志与崩溃报告', icon: ScrollText, phase: 'Phase 2' },
  { id: 'settings', label: 'Settings', caption: 'Java 与启动参数', icon: Settings2, phase: 'Phase 3' },
  { id: 'about', label: 'About', caption: '品牌与许可证', icon: Info, phase: 'Phase 2' },
];

const PRIMARY_ROUTES: readonly RouteId[] = ['home', 'accounts', 'versions', 'downloads', 'logs'];
const SECONDARY_ROUTES: readonly RouteId[] = ['settings', 'about'];

interface SidebarProps {
  activeRoute: RouteId;
}

export function Sidebar({ activeRoute }: SidebarProps) {
  const renderItem = (item: NavEntry) => {
    const Icon = item.icon;
    const active = item.id === activeRoute;
    return (
      <button
        key={item.id}
        type="button"
        className={active ? 'rail__item rail__item--active' : 'rail__item'}
        aria-label={item.label}
        aria-current={active ? 'page' : undefined}
        data-tooltip={item.label}
        onClick={() => navigate(item.id)}
      >
        <Icon size={19} strokeWidth={1.75} aria-hidden="true" />
      </button>
    );
  };

  return (
    <aside className="rail" aria-label="主导航">
      <div className="rail__brand" aria-hidden="true">
        <BrandMark size={32} />
      </div>
      <nav className="rail__nav" aria-label="功能导航">
        <div className="rail__group">
          {NAV_ITEMS.filter((item) => PRIMARY_ROUTES.includes(item.id)).map(renderItem)}
        </div>
        <div className="rail__group rail__group--bottom">
          {NAV_ITEMS.filter((item) => SECONDARY_ROUTES.includes(item.id)).map(renderItem)}
        </div>
      </nav>
    </aside>
  );
}
