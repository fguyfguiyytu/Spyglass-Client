export interface GameStatus {
  state: 'idle' | 'running' | 'exited' | 'failed' | string;
  instanceId: string | null;
  instanceName: string | null;
  pid: number | null;
  startedAt: number | null;
  finishedAt: number | null;
  exitCode: number | null;
  logPath: string | null;
  message: string;
}
