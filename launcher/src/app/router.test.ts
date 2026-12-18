import { describe, expect, it } from 'vitest';
import { navigate, parseRoute, routeHash } from './router';

describe('hash router', () => {
  it('maps known hashes to routes and falls back to home', () => {
    expect(parseRoute('#/home')).toBe('home');
    expect(parseRoute('#/accounts')).toBe('accounts');
    expect(parseRoute('#/logs')).toBe('logs');
    expect(parseRoute('#/about')).toBe('about');
    expect(parseRoute('#/settings?tab=java')).toBe('settings');
    expect(parseRoute('')).toBe('home');
    expect(parseRoute('#/unknown')).toBe('home');
  });

  it('builds stable hashes and navigates through location.hash', () => {
    expect(routeHash('downloads')).toBe('#/downloads');
    window.location.hash = '';
    navigate('versions');
    expect(window.location.hash).toBe('#/versions');
    expect(parseRoute(window.location.hash)).toBe('versions');
  });
});
