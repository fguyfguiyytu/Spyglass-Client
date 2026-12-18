import { invoke } from '@tauri-apps/api/core';
import type { LogExportResult, LogFileEntry, LogReadResult } from '../types/logs';

export const LOG_COMMANDS = {
  list: 'logs_list',
  read: 'logs_read',
  reveal: 'logs_reveal',
  export: 'logs_export',
} as const;

export function fetchLogs(): Promise<LogFileEntry[]> {
  return invoke<LogFileEntry[]>(LOG_COMMANDS.list);
}

export function readLog(entryId: string): Promise<LogReadResult> {
  return invoke<LogReadResult>(LOG_COMMANDS.read, { entryId });
}

export function revealLog(entryId: string | null = null): Promise<void> {
  return invoke<void>(LOG_COMMANDS.reveal, { entryId });
}

export function exportLogs(entryId: string | null = null): Promise<LogExportResult> {
  return invoke<LogExportResult>(LOG_COMMANDS.export, { entryId });
}
