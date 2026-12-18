export type LogCategory = 'launcher' | 'install' | 'game' | 'crash';

export interface LogFileEntry {
  id: string;
  category: LogCategory;
  title: string;
  instanceId: string | null;
  instanceName: string | null;
  relativePath: string;
  sizeBytes: number;
  modifiedAtMs: number;
}

export interface LogReadResult {
  entry: LogFileEntry;
  content: string;
  truncated: boolean;
}
