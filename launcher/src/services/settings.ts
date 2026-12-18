import { invoke } from '@tauri-apps/api/core';
import type { JavaDetectionResult, JavaRuntime, LauncherSettings, SettingsView } from '../types/settings';

export const SETTINGS_COMMANDS = {
  get: 'settings_get',
  save: 'settings_save',
  javaDetect: 'java_detect',
  javaInspect: 'java_inspect',
} as const;

export function fetchSettings(): Promise<SettingsView> {
  return invoke<SettingsView>(SETTINGS_COMMANDS.get);
}

export function saveSettings(settings: LauncherSettings): Promise<SettingsView> {
  return invoke<SettingsView>(SETTINGS_COMMANDS.save, { settings });
}

export function detectJava(): Promise<JavaDetectionResult> {
  return invoke<JavaDetectionResult>(SETTINGS_COMMANDS.javaDetect);
}

export function inspectJava(path: string): Promise<JavaRuntime> {
  return invoke<JavaRuntime>(SETTINGS_COMMANDS.javaInspect, { path });
}
