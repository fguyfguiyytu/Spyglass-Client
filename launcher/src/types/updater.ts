export interface UpdateAsset {
  name: string;
  kind: 'nsis' | 'msi' | 'portable' | string;
  sizeBytes: number;
  sha256: string;
  downloadUrl: string;
}

export interface UpdateCheckResult {
  currentVersion: string;
  latestVersion: string;
  updateAvailable: boolean;
  isPrerelease: boolean;
  tagName: string;
  releaseName: string;
  publishedAt: string;
  releaseNotes: string;
  releaseUrl: string;
  asset: UpdateAsset | null;
}

export interface UpdateProgress {
  downloadedBytes: number;
  totalBytes: number;
  percent: number;
}

export interface UpdateDownloadResult {
  version: string;
  fileName: string;
  relativePath: string;
  sizeBytes: number;
  sha256: string;
  kind: string;
  releaseUrl: string;
}

export interface UpdateRunResult {
  message: string;
}
