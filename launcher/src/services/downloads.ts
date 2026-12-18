import { invoke } from '@tauri-apps/api/core';
import type { DownloadTask, InstallJob } from '../types/downloads';

export const DOWNLOAD_COMMANDS = {
  listDownloads: 'downloads_list',
  listInstalls: 'installs_list',
  startInstall: 'instances_install',
} as const;

export function fetchDownloadTasks(): Promise<DownloadTask[]> {
  return invoke<DownloadTask[]>(DOWNLOAD_COMMANDS.listDownloads);
}

export function fetchInstallJobs(): Promise<InstallJob[]> {
  return invoke<InstallJob[]>(DOWNLOAD_COMMANDS.listInstalls);
}

export function startInstanceInstall(instanceId: string): Promise<InstallJob> {
  return invoke<InstallJob>(DOWNLOAD_COMMANDS.startInstall, { instanceId });
}
