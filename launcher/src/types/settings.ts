export interface LauncherSettings {
  manifestVersion: number;
  windowWidth: number;
  windowHeight: number;
  javaPath: string | null;
  minMemoryMb: number;
  maxMemoryMb: number;
  jvmArguments: string[];
  gameDirectory: string | null;
  cacheDirectory: string | null;
}

export interface SettingsView {
  settings: LauncherSettings;
  defaultGameDirectory: string;
  defaultCacheDirectory: string;
  warning: string | null;
}

export interface JavaRuntime {
  path: string;
  version: string;
  major: number;
  vendor: string;
  architecture: string;
  java8Compatible: boolean;
}

export interface JavaDetectionResult {
  runtimes: JavaRuntime[];
  selectedPath: string | null;
  warning: string | null;
}
