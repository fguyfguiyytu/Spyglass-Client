import { useEffect, useMemo, useState } from 'react';
import { Sidebar } from '../components/Sidebar';
import { TopBar } from '../components/TopBar';
import { AboutPage } from '../features/about/AboutPage';
import { AccountsPage } from '../features/accounts/AccountsPage';
import { DownloadsPage } from '../features/downloads/DownloadsPage';
import { LogsPage } from '../features/logs/LogsPage';
import { SettingsPage } from '../features/settings/SettingsPage';
import { VersionsPage } from '../features/versions/VersionsPage';
import { HomePage } from '../features/system/HomePage';
import { useBackendStatus } from '../features/system/useBackendStatus';
import { parseRoute, type RouteId } from './router';

const PAGE_TITLES: Record<RouteId, string> = {
  home: 'Launchpad',
  accounts: 'Accounts',
  versions: 'Versions',
  downloads: 'Downloads',
  logs: 'Logs',
  settings: 'Settings',
  about: 'About',
};

export default function App() {
  const [route, setRoute] = useState<RouteId>(() => parseRoute(window.location.hash));
  const backend = useBackendStatus();

  useEffect(() => {
    const onHashChange = () => setRoute(parseRoute(window.location.hash));
    window.addEventListener('hashchange', onHashChange);
    if (!window.location.hash) {
      window.history.replaceState(null, '', '#/home');
    }
    return () => window.removeEventListener('hashchange', onHashChange);
  }, []);

  const online = useMemo(() => {
    if (backend.appInfo && backend.ping && !backend.error) {
      return true;
    }
    if (backend.error) {
      return false;
    }
    return null;
  }, [backend.appInfo, backend.ping, backend.error]);

  return (
    <div className="app-shell">
      <Sidebar activeRoute={route} />
      <main className="workspace">
        <TopBar
          title={PAGE_TITLES[route]}
          online={online}
          version={backend.appInfo?.version ?? null}
        />
        <div className="workspace__body">
          <div className="page-transition" key={route}>
            {route === 'home' ? (
              <HomePage status={backend} onRefresh={backend.refresh} />
            ) : route === 'accounts' ? (
              <AccountsPage />
            ) : route === 'settings' ? (
              <SettingsPage />
            ) : route === 'versions' ? (
              <VersionsPage />
            ) : route === 'downloads' ? (
              <DownloadsPage />
            ) : route === 'logs' ? (
              <LogsPage />
            ) : (
              <AboutPage
                appInfo={backend.appInfo}
                loading={backend.loading}
                error={backend.error}
                onRefresh={backend.refresh}
              />
            )}
          </div>
        </div>
      </main>
    </div>
  );
}
