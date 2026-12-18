import { invoke } from '@tauri-apps/api/core';
import { listen } from '@tauri-apps/api/event';
import type { UpdateCheckResult, UpdateDownloadResult, UpdateProgress, UpdateRunResult } from '../types/updater';

export const UPDATE_COMMANDS = {
  check: 'updates_check',
  download: 'updates_download',
  runInstaller: 'updates_run_installer',
} as const;

export const UPDATE_PROGRESS_EVENT = 'update-progress';

export function checkForUpdates(): Promise<UpdateCheckResult> {
  return invoke<UpdateCheckResult>(UPDATE_COMMANDS.check);
}

export function downloadUpdate(): Promise<UpdateDownloadResult> {
  return invoke<UpdateDownloadResult>(UPDATE_COMMANDS.download);
}

export function runUpdateInstaller(): Promise<UpdateRunResult> {
  return invoke<UpdateRunResult>(UPDATE_COMMANDS.runInstaller);
}

export function subscribeUpdateProgress(handler: (progress: UpdateProgress) => void): Promise<() => void> {
  return listen<UpdateProgress>(UPDATE_PROGRESS_EVENT, (event) => handler(event.payload));
}
