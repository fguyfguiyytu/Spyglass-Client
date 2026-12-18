import { beforeEach, describe, expect, it, vi } from 'vitest';
import { invoke } from '@tauri-apps/api/core';
import { BACKEND_COMMANDS, describeError, fetchAppInfo, pingBackend } from './backend';
import type { AppInfo, PingResponse } from '../types/backend';

vi.mock('@tauri-apps/api/core', () => ({
  invoke: vi.fn(),
}));

const mockedInvoke = vi.mocked(invoke);

const APP_INFO: AppInfo = {
  name: 'Spyglass Launcher',
  version: '0.1.0',
  tauriVersion: '2.13.1',
  targetMinecraft: '1.8.9',
  targetForge: '11.15.1.2318',
  targetJava: 'Java 8 (JDK)',
  platform: 'Windows',
  architecture: 'x64',
  buildProfile: 'development',
  foundationPhase: 'Phase 1 — Foundation',
};

const PING: PingResponse = {
  message: 'pong',
  protocolVersion: '1',
  serverTimeMs: 1_700_000_000_000,
  runtime: 'Rust · Spyglass Launcher 0.1.0 (Tauri 2.13.1)',
};

describe('backend IPC service', () => {
  beforeEach(() => {
    mockedInvoke.mockReset();
  });

  it('invokes the exact Tauri command for application metadata', async () => {
    mockedInvoke.mockResolvedValueOnce(APP_INFO);
    await expect(fetchAppInfo()).resolves.toEqual(APP_INFO);
    expect(mockedInvoke).toHaveBeenCalledTimes(1);
    expect(mockedInvoke).toHaveBeenCalledWith(BACKEND_COMMANDS.appInfo);
  });

  it('invokes the exact Tauri command for the real backend ping', async () => {
    mockedInvoke.mockResolvedValueOnce(PING);
    await expect(pingBackend()).resolves.toEqual(PING);
    expect(mockedInvoke).toHaveBeenCalledWith(BACKEND_COMMANDS.ping);
  });

  it('propagates backend errors instead of returning fabricated data', async () => {
    mockedInvoke.mockRejectedValueOnce(new Error('command get_app_info not found'));
    await expect(fetchAppInfo()).rejects.toThrow('command get_app_info not found');
  });

  it('turns unknown error shapes into a helpful Chinese message', () => {
    expect(describeError(new Error('boom'))).toBe('boom');
    expect(describeError('raw failure')).toBe('raw failure');
    expect(describeError(null)).toContain('Tauri 后端');
    expect(describeError('   ')).toContain('Tauri 后端');
  });
});
