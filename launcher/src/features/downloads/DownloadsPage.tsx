import { useEffect, useMemo, useState } from 'react';
import { listen } from '@tauri-apps/api/event';
import { AlertTriangle, CheckCircle2, CloudDownload, ExternalLink, LoaderCircle, RefreshCw, ShieldCheck } from 'lucide-react';
import { navigate } from '../../app/router';
import { describeError } from '../../services/backend';
import { fetchDownloadTasks, fetchInstallJobs } from '../../services/downloads';
import type { DownloadTask, InstallJob } from '../../types/downloads';

export function formatBytes(value: number): string {
  if (!Number.isFinite(value) || value <= 0) return '0 B';
  const units = ['B', 'KB', 'MB', 'GB'];
  let size = value;
  let index = 0;
  while (size >= 1024 && index < units.length - 1) { size /= 1024; index++; }
  return `${size >= 100 || index === 0 ? size.toFixed(0) : size.toFixed(1)} ${units[index]}`;
}

export function formatSpeed(value: number): string { return value > 0 ? `${formatBytes(value)}/s` : '—'; }

export function formatEta(value: number | null): string {
  if (value === null) return '—';
  if (value < 60) return `${value} 秒`;
  return `${Math.floor(value / 60)} 分 ${String(value % 60).padStart(2, '0')} 秒`;
}

export function describeInstallStage(stage: string): string {
  switch (stage) {
    case 'preparing': return '检查环境与官方清单';
    case 'downloading_minecraft': return '下载并校验 Minecraft 文件';
    case 'extracting_natives': return '解压 Windows 原生库';
    case 'install_forge': return '安装 Forge';
    case 'verifying': return '校验安装文件';
    case 'complete': return '安装完成';
    case 'failed': return '安装失败';
    default: return stage;
  }
}

export function describeDownloadState(state: DownloadTask['state']): string {
  switch (state) {
    case 'queued': return '排队中';
    case 'downloading': return '下载中';
    case 'completed': return '已完成';
    case 'failed': return '失败';
    default: return state;
  }
}

export function DownloadsPage() {
  const [downloads, setDownloads] = useState<DownloadTask[]>([]);
  const [jobs, setJobs] = useState<InstallJob[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [updatedAt, setUpdatedAt] = useState<number | null>(null);

  const refresh = async () => {
    try {
      const [tasks, installJobs] = await Promise.all([fetchDownloadTasks(), fetchInstallJobs()]);
      setDownloads(tasks);
      setJobs(installJobs);
      setError(null);
      setUpdatedAt(Date.now());
    } catch (refreshError) {
      setError(describeError(refreshError));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    let disposed = false;
    const unsubscribers: Array<() => void> = [];
    const safeRefresh = async () => {
      if (disposed) return;
      await refresh();
    };
    void safeRefresh();
    void (async () => {
      try {
        const offDownload = await listen<DownloadTask>('download-progress', (event) => {
          const task = event.payload;
          setDownloads((previous) => [...previous.filter((entry) => entry.id !== task.id), task]);
          setUpdatedAt(Date.now());
        });
        const offInstall = await listen<InstallJob>('install-progress', (event) => {
          const job = event.payload;
          setJobs((previous) => [job, ...previous.filter((entry) => entry.instanceId !== job.instanceId)]);
          setUpdatedAt(Date.now());
        });
        if (disposed) { offDownload(); offInstall(); } else { unsubscribers.push(offDownload, offInstall); }
      } catch {
        // Polling below remains active if event registration is unavailable.
      }
    })();
    const timer = window.setInterval(() => void safeRefresh(), 1800);
    return () => {
      disposed = true;
      window.clearInterval(timer);
      unsubscribers.forEach((unsubscribe) => unsubscribe());
    };
  }, []);

  const orderedJobs = useMemo(() => [...jobs].sort((a, b) => b.startedAt - a.startedAt), [jobs]);
  const activeDownloads = useMemo(() => downloads.filter((task) => task.state === 'downloading' || task.state === 'queued'), [downloads]);
  const recentDownloads = useMemo(
    () => [...downloads].sort((a, b) => Number(b.id.replace(/\D/g, '')) - Number(a.id.replace(/\D/g, ''))).slice(0, 12),
    [downloads],
  );
  const stats = useMemo(() => ({
    active: activeDownloads.length,
    completed: downloads.filter((task) => task.state === 'completed' && task.verified).length,
    failed: downloads.filter((task) => task.state === 'failed').length,
  }), [downloads, activeDownloads.length]);

  return (
    <div className="downloads-page">
      <div className="versions-page__header">
        <div>
          <h2>下载与安装</h2>
          <p>真实下载队列与 Minecraft 1.8.9 + Forge 安装进度；基础文件下载完成后进行 SHA-1 校验并原子提交。</p>
        </div>
        <button type="button" className="btn btn--small" onClick={() => void refresh()} disabled={loading}>
          <RefreshCw size={14} className={loading ? 'spin' : undefined} aria-hidden="true" />
          刷新
        </button>
      </div>

      {error && (
        <div className="alert accounts-alert" role="alert">
          <AlertTriangle size={16} className="alert__icon" aria-hidden="true" />
          <div className="alert__copy"><strong>无法读取下载状态</strong><p>{error}</p></div>
        </div>
      )}

      <section className="download-summary" aria-label="下载摘要">
        <div className="download-stat">
          <span className="download-stat__icon download-stat__icon--cyan" aria-hidden="true"><CloudDownload size={17} /></span>
          <div><strong>{stats.active}</strong><span>活动下载</span></div>
        </div>
        <div className="download-stat">
          <span className="download-stat__icon download-stat__icon--green" aria-hidden="true"><ShieldCheck size={17} /></span>
          <div><strong>{stats.completed}</strong><span>已完成并校验</span></div>
        </div>
        <div className="download-stat">
          <span className={stats.failed > 0 ? 'download-stat__icon download-stat__icon--error' : 'download-stat__icon'} aria-hidden="true"><AlertTriangle size={17} /></span>
          <div><strong>{stats.failed}</strong><span>失败任务</span></div>
        </div>
        {updatedAt && <span className="download-updated">最近更新 {new Date(updatedAt).toLocaleTimeString('zh-CN', { hour12: false })}</span>}
      </section>

      <div className="downloads-layout">
        <section className="downloads-panel" aria-label="游戏安装任务">
          <div className="versions-section-head"><h3>游戏安装</h3><span>{orderedJobs.length} 个任务</span></div>
          {orderedJobs.length === 0 ? (
            <div className="versions-empty">
              <CloudDownload size={22} strokeWidth={1.6} aria-hidden="true" />
              <strong>还没有安装任务</strong>
              <span>前往 Versions 创建或选择实例并点击“安装游戏”，进度会实时显示在这里。</span>
              <button type="button" className="btn btn--small" onClick={() => navigate('versions')}>
                前往 Versions <ExternalLink size={12} aria-hidden="true" />
              </button>
            </div>
          ) : (
            <div className="install-job-list">
              {orderedJobs.map((job) => {
                const running = job.state === 'running' || job.state === 'queued';
                const failed = job.state === 'failed';
                const completed = job.state === 'completed';
                return (
                  <article key={job.instanceId} className="install-job">
                    <div className="install-job__head">
                      <div className="install-job__title">
                        <strong>{job.instanceName}</strong>
                        <span className="account-card__meta">Minecraft 1.8.9 · Forge</span>
                      </div>
                      <span className={completed ? 'account-badge account-badge--active' : failed ? 'account-badge account-badge--warning' : 'account-badge'}>
                        {completed ? <CheckCircle2 size={11} aria-hidden="true" /> : running ? <LoaderCircle size={11} className="spin" aria-hidden="true" /> : <AlertTriangle size={11} aria-hidden="true" />}
                        {describeInstallStage(job.stage)}
                      </span>
                    </div>
                    <div className="install-job__progress-row">
                      <div className="progress-track" role="progressbar" aria-valuemin={0} aria-valuemax={100} aria-valuenow={job.percent} aria-label={`${job.instanceName} 安装进度`}>
                        <div className={failed ? 'progress-fill progress-fill--error' : completed ? 'progress-fill progress-fill--success' : 'progress-fill'} style={{ width: `${Math.max(0, Math.min(100, job.percent))}%` }} />
                      </div>
                      <span className="progress-value">{job.percent}%</span>
                    </div>
                    <p className={failed ? 'install-job__message install-job__message--error' : 'install-job__message'} role={failed ? 'alert' : 'status'}>
                      {failed ? job.error ?? '安装失败' : job.message}
                    </p>
                    {job.totalTasks > 0 && <span className="install-job__meta">已校验文件 {job.completedTasks} / {job.totalTasks}</span>}
                  </article>
                );
              })}
            </div>
          )}
        </section>

        <section className="downloads-panel" aria-label="文件下载队列">
          <div className="versions-section-head"><h3>文件下载队列</h3><span>{activeDownloads.length > 0 ? `${activeDownloads.length} 个活动任务` : '无活动任务'}</span></div>
          {recentDownloads.length === 0 ? (
            <div className="versions-empty">
              <CloudDownload size={22} strokeWidth={1.6} aria-hidden="true" />
              <strong>暂无下载记录</strong>
              <span>安装 Minecraft 与 Forge 时，每个官方文件的下载进度、速度与校验状态会显示在这里。</span>
            </div>
          ) : (
            <div className="download-task-list">
              {recentDownloads.map((task) => {
                const total = task.totalBytes && task.totalBytes > 0 ? task.totalBytes : null;
                const percent = total ? Math.min(100, Math.round((task.downloadedBytes / total) * 100)) : task.state === 'completed' ? 100 : 0;
                const failed = task.state === 'failed';
                const completed = task.state === 'completed';
                return (
                  <article key={task.id} className="download-task">
                    <div className="download-task__head">
                      <span className="download-task__label" title={task.label}>{task.label}</span>
                      <span className={completed ? 'download-state download-state--success' : failed ? 'download-state download-state--error' : 'download-state'}>
                        {completed ? '已校验' : failed ? '失败' : describeDownloadState(task.state)}
                      </span>
                    </div>
                    <div className="progress-track progress-track--thin" role="progressbar" aria-valuemin={0} aria-valuemax={100} aria-valuenow={percent} aria-label={`${task.label} 下载进度`}>
                      <div className={failed ? 'progress-fill progress-fill--error' : completed ? 'progress-fill progress-fill--success' : 'progress-fill'} style={{ width: `${percent}%` }} />
                    </div>
                    <div className="download-task__meta">
                      <span>{formatBytes(task.downloadedBytes)}{total ? ` / ${formatBytes(total)}` : ''}</span>
                      <span>{completed ? 'SHA 校验通过' : failed ? `${task.attempts} 次尝试` : `${formatSpeed(task.speedBps)} · 剩余 ${formatEta(task.etaSeconds)}`}</span>
                    </div>
                    {failed && task.error && <p className="download-task__error">{task.error}</p>}
                  </article>
                );
              })}
            </div>
          )}
        </section>
      </div>
      <p className="settings-note downloads-note">
        <ShieldCheck size={12} aria-hidden="true" />
        下载仅接受 Mojang / Forge 官方 HTTPS 地址；失败自动重试，哈希不匹配的文件会被丢弃且不会写入游戏目录。Forge 官方安装器会校验并安装其库。
      </p>
    </div>
  );
}
