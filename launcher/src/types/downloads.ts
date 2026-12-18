export type DownloadTaskState = 'queued' | 'downloading' | 'completed' | 'failed';

export interface DownloadTask {
  id: string;
  label: string;
  relativePath: string;
  state: DownloadTaskState;
  downloadedBytes: number;
  totalBytes: number | null;
  speedBps: number;
  etaSeconds: number | null;
  attempts: number;
  verified: boolean;
  error: string | null;
}

export type InstallJobState = 'queued' | 'running' | 'completed' | 'failed';

export interface InstallJob {
  instanceId: string;
  instanceName: string;
  state: InstallJobState;
  stage: string;
  message: string;
  completedTasks: number;
  totalTasks: number;
  percent: number;
  startedAt: number;
  finishedAt: number | null;
  error: string | null;
  logPath: string;
}
