import { invoke } from '@tauri-apps/api/core';
import type { AppInfo, PingResponse } from '../types/backend';

export const BACKEND_COMMANDS = {
  appInfo: 'get_app_info',
  ping: 'ping_backend',
  openProjectLink: 'open_project_link',
} as const;

export type ProjectLinkId = 'repository' | 'issues' | 'appid_review' | 'releases';

/**
 * Reads launcher metadata from the Rust core. This is the single bridge
 * between the React UI and Tauri commands in Phase 1.
 */
export function fetchAppInfo(): Promise<AppInfo> {
  return invoke<AppInfo>(BACKEND_COMMANDS.appInfo);
}

/**
 * Calls the Rust backend and returns its real protocol/time response used to
 * prove the IPC bridge is alive.
 */
export function pingBackend(): Promise<PingResponse> {
  return invoke<PingResponse>(BACKEND_COMMANDS.ping);
}

export function openProjectLink(resource: ProjectLinkId): Promise<void> {
  return invoke<void>(BACKEND_COMMANDS.openProjectLink, { resource });
}

export function describeError(error: unknown): string {
  if (error instanceof Error && error.message) {
    return error.message;
  }
  if (typeof error === 'string' && error.trim()) {
    return error;
  }
  return '无法连接 Tauri 后端，请通过 npm run tauri:dev 启动启动器。';
}
