import { ChevronRight } from 'lucide-react';

interface TopBarProps {
  title: string;
  online: boolean | null;
  version: string | null;
}

export function TopBar({ title, online, version }: TopBarProps) {
  const status = online === null ? 'connecting' : online ? 'online' : 'offline';
  const statusText = online === null ? 'CONNECTING' : online ? 'ONLINE' : 'OFFLINE';

  return (
    <header className="topbar">
      <div className="topbar__crumbs">
        <span className="topbar__brand">Spyglass</span>
        <ChevronRight className="topbar__separator" size={14} strokeWidth={1.8} aria-hidden="true" />
        <h1>{title}</h1>
      </div>
      <div className="topbar__right">
        <span className={`status-pill status-pill--${status}`} title="Rust ↔ React IPC 状态">
          <span className="status-pill__dot" aria-hidden="true" />
          <span>{statusText}</span>
        </span>
        {version && <span className="topbar__version">v{version}</span>}
      </div>
    </header>
  );
}
