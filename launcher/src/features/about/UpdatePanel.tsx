import { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  Download,
  ExternalLink,
  LoaderCircle,
  RefreshCw,
  Rocket,
  ShieldCheck,
} from 'lucide-react';
import { describeError, openProjectLink } from '../../services/backend';
import {
  checkForUpdates,
  downloadUpdate,
  runUpdateInstaller,
  subscribeUpdateProgress,
} from '../../services/updater';
import type {
  UpdateCheckResult,
  UpdateDownloadResult,
  UpdateProgress,
} from '../../types/updater';

export function formatUpdateBytes(value: number): string {
  if (!Number.isFinite(value) || value <= 0) return '0 B';
  const units = ['B', 'KB', 'MB', 'GB'];
  let size = value;
  let index = 0;
  while (size >= 1024 && index < units.length - 1) {
    size /= 1024;
    index++;
  }
  return `${size >= 100 || index === 0 ? size.toFixed(0) : size.toFixed(1)} ${units[index]}`;
}

export function formatPublishedAt(value: string): string {
  if (!value) return '';
  const parsed = new Date(value);
  if (Number.isNaN(parsed.getTime())) return value;
  return parsed.toLocaleString('zh-CN', { hour12: false });
}

export function describeAssetKind(kind: string): string {
  switch (kind) {
    case 'nsis':
      return 'NSIS 安装程序';
    case 'msi':
      return 'MSI 安装包';
    case 'portable':
      return '便携版可执行文件';
    default:
      return kind;
  }
}

interface UpdatePanelProps {
  /** Version reported by the running backend; displayed before a network check completes. */
  currentVersion: string;
  /** Check automatically when the panel appears. */
  autoCheck?: boolean;
}

export function UpdatePanel({ currentVersion, autoCheck = true }: UpdatePanelProps) {
  const [checking, setChecking] = useState(false);
  const [result, setResult] = useState<UpdateCheckResult | null>(null);
  const [checkError, setCheckError] = useState<string | null>(null);
  const [downloading, setDownloading] = useState(false);
  const [progress, setProgress] = useState<UpdateProgress | null>(null);
  const [downloadError, setDownloadError] = useState<string | null>(null);
  const [downloaded, setDownloaded] = useState<UpdateDownloadResult | null>(null);
  const [confirmingRun, setConfirmingRun] = useState(false);
  const [running, setRunning] = useState(false);
  const [runNotice, setRunNotice] = useState<string | null>(null);
  const [runError, setRunError] = useState<string | null>(null);
  const [linkError, setLinkError] = useState<string | null>(null);
  const mounted = useRef(true);

  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);

  const resetActionState = () => {
    setDownloading(false);
    setProgress(null);
    setDownloadError(null);
    setDownloaded(null);
    setConfirmingRun(false);
    setRunning(false);
    setRunNotice(null);
    setRunError(null);
    setLinkError(null);
  };

  const runCheck = useCallback(async () => {
    setChecking(true);
    setCheckError(null);
    resetActionState();
    try {
      const next = await checkForUpdates();
      if (!mounted.current) return;
      setResult(next);
    } catch (error) {
      if (!mounted.current) return;
      setResult(null);
      setCheckError(describeError(error));
    } finally {
      if (mounted.current) setChecking(false);
    }
  }, []);

  useEffect(() => {
    if (autoCheck) {
      void runCheck();
    }
  }, [autoCheck, runCheck]);

  const handleDownload = async () => {
    if (!result || !result.updateAvailable) return;
    if (!result.asset) {
      setDownloadError('该版本未提供适用于 Windows x64 的安装包，请前往发布页手动下载。');
      return;
    }
    setDownloading(true);
    setDownloadError(null);
    setRunNotice(null);
    setRunError(null);
    setConfirmingRun(false);
    setDownloaded(null);
    setProgress({ downloadedBytes: 0, totalBytes: result.asset.sizeBytes, percent: 0 });
    let unsubscribe: (() => void) | null = null;
    try {
      unsubscribe = await subscribeUpdateProgress((next) => {
        if (mounted.current) setProgress(next);
      });
    } catch {
      // The download still works without progress events; the invocation returns the final result.
    }
    try {
      const downloadedResult = await downloadUpdate();
      if (!mounted.current) return;
      setDownloaded(downloadedResult);
      setProgress({
        downloadedBytes: downloadedResult.sizeBytes,
        totalBytes: downloadedResult.sizeBytes,
        percent: 100,
      });
    } catch (error) {
      if (!mounted.current) return;
      setDownloadError(describeError(error));
      setProgress(null);
    } finally {
      if (unsubscribe) unsubscribe();
      if (mounted.current) setDownloading(false);
    }
  };

  const handleRunInstaller = async () => {
    setRunning(true);
    setRunError(null);
    setRunNotice(null);
    try {
      const outcome = await runUpdateInstaller();
      if (!mounted.current) return;
      setRunNotice(outcome.message);
      setConfirmingRun(false);
    } catch (error) {
      if (!mounted.current) return;
      setRunError(describeError(error));
    } finally {
      if (mounted.current) setRunning(false);
    }
  };

  const handleOpenReleases = async () => {
    setLinkError(null);
    try {
      await openProjectLink('releases');
    } catch (error) {
      setLinkError(describeError(error));
    }
  };

  const asset = result?.asset ?? null;
  const canAutoInstall = asset !== null && (asset.kind === 'nsis' || asset.kind === 'msi');
  const percent = progress ? Math.max(0, Math.min(100, progress.percent)) : 0;

  return (
    <section className="about-panel update-panel" aria-label="启动器更新">
      <div className="versions-section-head update-panel__head">
        <div>
          <h3>启动器更新</h3>
          <span>检查项目公开 GitHub Releases，下载后先验证 SHA-256 再允许运行</span>
        </div>
        <div className="update-panel__actions">
          <button
            type="button"
            className="btn btn--small btn--secondary"
            onClick={() => void handleOpenReleases()}
          >
            <ExternalLink size={13} aria-hidden="true" />
            打开发布页
          </button>
          <button
            type="button"
            className="btn btn--small"
            onClick={() => void runCheck()}
            disabled={checking || downloading || running}
          >
            <RefreshCw size={13} className={checking ? 'spin' : undefined} aria-hidden="true" />
            检查更新
          </button>
        </div>
      </div>

      {linkError && (
        <div className="alert accounts-alert update-alert" role="alert">
          <AlertTriangle size={15} className="alert__icon" aria-hidden="true" />
          <div className="alert__copy">
            <strong>无法打开项目发布页</strong>
            <p>{linkError}</p>
          </div>
        </div>
      )}

      <div className="update-status" role="status" aria-live="polite" data-testid="update-status">
        {checking ? (
          <>
            <LoaderCircle size={15} className="spin" aria-hidden="true" />
            <span>正在检查更新…</span>
          </>
        ) : checkError ? (
          <span className="update-status__muted">无法完成更新检查；当前运行 v{currentVersion}。</span>
        ) : result ? (
          result.updateAvailable ? (
            <>
              <Rocket size={15} aria-hidden="true" />
              <span>
                发现新版本 <strong>v{result.latestVersion}</strong>
                {result.isPrerelease && <span className="update-badge">预发布</span>}
                <span className="update-status__muted"> · 当前 v{result.currentVersion}</span>
              </span>
            </>
          ) : (
            <>
              <CheckCircle2 size={15} aria-hidden="true" />
              <span>
                已是最新版本 <strong>v{result.latestVersion}</strong>
                {result.isPrerelease && <span className="update-badge">预发布渠道</span>}
                <span className="update-status__muted"> · 当前 v{currentVersion}</span>
              </span>
            </>
          )
        ) : (
          <span className="update-status__muted">当前运行 v{currentVersion}；点击“检查更新”查询公开版本。</span>
        )}
      </div>

      {checkError && (
        <div className="alert accounts-alert update-alert" role="alert">
          <AlertTriangle size={15} className="alert__icon" aria-hidden="true" />
          <div className="alert__copy">
            <strong>无法检查更新</strong>
            <p>{checkError}</p>
          </div>
        </div>
      )}

      {result && result.updateAvailable && !checking && (
        <div className="update-body">
          <div className="update-release-meta">
            <span>{result.releaseName || result.tagName}</span>
            {result.publishedAt && <span>发布于 {formatPublishedAt(result.publishedAt)}</span>}
          </div>
          {result.releaseNotes && <pre className="update-notes" aria-label="更新说明">{result.releaseNotes}</pre>}
          {asset ? (
            <p className="update-asset-line">
              <ShieldCheck size={13} aria-hidden="true" />
              <span>
                {describeAssetKind(asset.kind)}：<code>{asset.name}</code> · {formatUpdateBytes(asset.sizeBytes)} ·
                SHA-256 <code>{asset.sha256.slice(0, 12)}…</code>
              </span>
            </p>
          ) : (
            <p className="update-asset-line update-asset-line--warn">
              <AlertTriangle size={13} aria-hidden="true" />
              <span>该版本未提供适用于 Windows x64 的安装包；请前往发布页手动查看。</span>
            </p>
          )}

          {!downloaded && (
            <div className="update-download-row">
              <button
                type="button"
                className="btn btn--small"
                onClick={() => void handleDownload()}
                disabled={downloading || !asset || running}
              >
                <Download size={14} aria-hidden="true" />
                {downloading ? '正在下载并校验…' : '下载并校验更新'}
              </button>
              {downloading && (
                <div className="update-progress">
                  <div
                    className="progress-track"
                    role="progressbar"
                    aria-label="更新下载进度"
                    aria-valuemin={0}
                    aria-valuemax={100}
                    aria-valuenow={percent}
                  >
                    <div className="progress-fill" style={{ width: `${percent}%` }} />
                  </div>
                  <span className="update-progress__label">
                    {progress ? `${formatUpdateBytes(progress.downloadedBytes)} / ${formatUpdateBytes(progress.totalBytes)} · ${percent}%` : '准备下载…'}
                  </span>
                </div>
              )}
            </div>
          )}

          {downloadError && (
            <div className="alert accounts-alert update-alert" role="alert">
              <AlertTriangle size={15} className="alert__icon" aria-hidden="true" />
              <div className="alert__copy">
                <strong>下载或校验失败</strong>
                <p>{downloadError}</p>
              </div>
            </div>
          )}

          {downloaded && (
            <div className="update-downloaded">
              <div className="update-downloaded__summary">
                <CheckCircle2 size={15} aria-hidden="true" />
                <span>
                  已下载并通过 SHA-256 校验：<code>{downloaded.fileName}</code>（{formatUpdateBytes(downloaded.sizeBytes)}）
                  <span className="update-status__muted"> · 保存于启动器数据目录 <code>{downloaded.relativePath}</code></span>
                </span>
              </div>
              {canAutoInstall ? (
                !confirmingRun ? (
                  <button
                    type="button"
                    className="btn btn--small btn--secondary"
                    onClick={() => setConfirmingRun(true)}
                    disabled={running}
                  >
                    <Rocket size={13} aria-hidden="true" />
                    运行安装程序
                  </button>
                ) : (
                  <div className="update-confirm" role="group" aria-label="确认运行更新安装程序">
                    <p>将运行刚下载并通过 SHA-256 校验的安装程序，由安装向导完成更新。是否继续？</p>
                    <div className="update-confirm__actions">
                      <button
                        type="button"
                        className="btn btn--small"
                        onClick={() => void handleRunInstaller()}
                        disabled={running}
                      >
                        {running ? <LoaderCircle size={13} className="spin" aria-hidden="true" /> : <Rocket size={13} aria-hidden="true" />}
                        确认运行
                      </button>
                      <button
                        type="button"
                        className="btn btn--small btn--secondary"
                        onClick={() => setConfirmingRun(false)}
                        disabled={running}
                      >
                        取消
                      </button>
                    </div>
                  </div>
                )
              ) : (
                <span className="update-status__muted">该资产不是安装程序，请从发布页手动更新。</span>
              )}
              {runError && (
                <div className="alert accounts-alert update-alert" role="alert">
                  <AlertTriangle size={15} className="alert__icon" aria-hidden="true" />
                  <div className="alert__copy">
                    <strong>无法启动更新安装程序</strong>
                    <p>{runError}</p>
                  </div>
                </div>
              )}
              {runNotice && (
                <p className="logs-notice update-notice" role="status">{runNotice}</p>
              )}
            </div>
          )}
        </div>
      )}
    </section>
  );
}
