export type RouteId = 'home' | 'accounts' | 'versions' | 'downloads' | 'logs' | 'settings' | 'about';

export const ROUTES: readonly RouteId[] = [
  'home',
  'accounts',
  'versions',
  'downloads',
  'logs',
  'settings',
  'about',
];

export function parseRoute(hash: string): RouteId {
  const cleaned = hash.replace(/^#\/?/, '').split('?')[0].toLowerCase();
  return (ROUTES as readonly string[]).includes(cleaned) ? (cleaned as RouteId) : 'home';
}

export function routeHash(route: RouteId): string {
  return `#/${route}`;
}

export function navigate(route: RouteId): void {
  const next = routeHash(route);
  if (window.location.hash !== next) {
    window.location.hash = next;
    // Some embedded webviews (and jsdom in tests) defer hashchange events.
    window.dispatchEvent(new Event('hashchange'));
  }
}
