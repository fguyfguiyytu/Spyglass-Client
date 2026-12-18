import { ArrowLeft, Clock3, LockKeyhole } from 'lucide-react';
import { navigate, type RouteId } from '../../app/router';
import { NAV_ITEMS } from '../../components/Sidebar';

interface PlaceholderPageProps {
  route: Exclude<RouteId, 'home' | 'accounts' | 'settings' | 'versions' | 'downloads'>;
}

const DESCRIPTIONS: Record<Exclude<RouteId, 'home' | 'accounts' | 'settings' | 'versions' | 'downloads'>, string> = {
  about: '完整的品牌、许可证与作者信息页面将在后续阶段实现。',
};

export function PlaceholderPage({ route }: PlaceholderPageProps) {
  const item = NAV_ITEMS.find((entry) => entry.id === route) ?? NAV_ITEMS[0];
  const Icon = item.icon;
  return (
    <section className="placeholder-page">
      <div className="placeholder-page__icon" aria-hidden="true">
        <Icon size={24} strokeWidth={1.6} />
      </div>
      <span className="phase-badge">
        <LockKeyhole size={12} aria-hidden="true" />
        <span>SCHEDULED · {item.phase.toUpperCase()}</span>
      </span>
      <h2>{item.label}</h2>
      <p className="placeholder-page__subtitle">{item.caption}</p>
      <p className="placeholder-page__description">{DESCRIPTIONS[route]}</p>
      <p className="placeholder-page__notice">
        <Clock3 size={14} aria-hidden="true" />
        <span>该功能尚未接入，此处不展示虚假功能。</span>
      </p>
      <button type="button" className="btn btn--secondary" onClick={() => navigate('home')}>
        <ArrowLeft size={15} aria-hidden="true" />
        返回 Home
      </button>
    </section>
  );
}
