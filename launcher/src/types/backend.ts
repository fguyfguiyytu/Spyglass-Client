export interface AppInfo {
  name: string;
  version: string;
  tauriVersion: string;
  targetMinecraft: string;
  targetForge: string;
  targetJava: string;
  platform: string;
  architecture: string;
  buildProfile: string;
  foundationPhase: string;
}

export interface PingResponse {
  message: string;
  protocolVersion: string;
  serverTimeMs: number;
  runtime: string;
}

export interface BackendStatus {
  appInfo: AppInfo | null;
  ping: PingResponse | null;
  roundTripMs: number | null;
  error: string | null;
  lastCheckedAt: number | null;
}
