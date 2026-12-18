import { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertTriangle,
  Boxes,
  Check,
  Copy,
  Download,
  HardDrive,
  Layers3,
  LoaderCircle,
  Play,
  Plus,
  RefreshCw,
  Trash2,
} from 'lucide-react';
import { describeError } from '../../services/backend';
import { fetchInstallJobs, startInstanceInstall } from '../../services/downloads';
import { launchGame } from '../../services/launcher';
import {
  copyInstance,
  createInstance,
  deleteInstance,
  fetchInstances,
  fetchVersionCatalog,
} from '../../services/versions';
import type { GameInstance, VersionCatalog } from '../../types/versions';
import type { InstallJob } from '../../types/downloads';

function installStageLabel(stage: string): string {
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

function defaultForge(catalog: VersionCatalog): string {
  const versions = catalog.forgeVersions;
  if (versions.some((version) => version.forgeVersion === catalog.targetForge)) {
    return catalog.targetForge;
  }
  return versions[0]?.forgeVersion ?? '';
}

export function VersionsPage() {
  const [catalog, setCatalog] = useState<VersionCatalog | null>(null);
  const [catalogLoading, setCatalogLoading] = useState(true);
  const [catalogError, setCatalogError] = useState<string | null>(null);
  const [instances, setInstances] = useState<GameInstance[]>([]);
  const [instancesLoading, setInstancesLoading] = useState(true);
  const [instancesError, setInstancesError] = useState<string | null>(null);
  const [jobs, setJobs] = useState<Record<string, InstallJob>>({});
  const [name, setName] = useState('');
  const [selectedForge, setSelectedForge] = useState('');
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [confirmRemove, setConfirmRemove] = useState<string | null>(null);
  const mounted = useRef(true);

  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);

  const reloadInstances = useCallback(async () => {
    setInstancesLoading(true);
    setInstancesError(null);
    try {
      const list = await fetchInstances();
      if (mounted.current) {
        setInstances(list);
      }
    } catch (loadError) {
      if (mounted.current) {
        setInstancesError(describeError(loadError));
      }
    } finally {
      if (mounted.current) {
        setInstancesLoading(false);
      }
    }
  }, []);

  const reloadCatalog = useCallback(async () => {
    setCatalogLoading(true);
    setCatalogError(null);
    try {
      const result = await fetchVersionCatalog();
      if (!mounted.current) {
        return;
      }
      setCatalog(result);
      setSelectedForge((previous) => {
        if (previous && result.forgeVersions.some((version) => version.forgeVersion === previous)) {
          return previous;
        }
        return defaultForge(result);
      });
    } catch (loadError) {
      if (mounted.current) {
        setCatalog(null);
        setCatalogError(describeError(loadError));
      }
    } finally {
      if (mounted.current) {
        setCatalogLoading(false);
      }
    }
  }, []);

  const reloadJobs = useCallback(async () => {
    try {
      const list = await fetchInstallJobs();
      if (!mounted.current) {
        return;
      }
      const map: Record<string, InstallJob> = {};
      list.forEach((job) => {
        map[job.instanceId] = job;
      });
      setJobs(map);
    } catch {
      // Existing jobs remain visible if the status endpoint is temporarily unavailable.
    }
  }, []);

  useEffect(() => {
    void reloadInstances();
    void reloadCatalog();
    void reloadJobs();
  }, [reloadInstances, reloadCatalog, reloadJobs]);

  const hasActiveJobs = Object.values(jobs).some((job) => job.state === 'running' || job.state === 'queued');
  useEffect(() => {
    if (!hasActiveJobs) {
      return;
    }
    let cancelled = false;
    const timer = window.setInterval(() => {
      void (async () => {
        try {
          const list = await fetchInstallJobs();
          if (cancelled || !mounted.current) {
            return;
          }
          const map: Record<string, InstallJob> = {};
          list.forEach((job) => {
            map[job.instanceId] = job;
          });
          setJobs(map);
          if (!list.some((job) => job.state === 'running' || job.state === 'queued')) {
            await reloadInstances();
          }
        } catch {
          // Keep polling while the installation continues.
        }
      })();
    }, 1200);
    return () => {
      cancelled = true;
      window.clearInterval(timer);
    };
  }, [hasActiveJobs, reloadInstances]);

  const handleInstall = async (instance: GameInstance) => {
    if (busy) {
      return;
    }
    setBusy(`install:${instance.id}`);
    setError(null);
    setNotice(null);
    try {
      const job = await startInstanceInstall(instance.id);
      if (!mounted.current) {
        return;
      }
      setJobs((previous) => ({ ...previous, [job.instanceId]: job }));
      setNotice(`已开始安装“${instance.name}”：下载与校验进度可在 Downloads 页面查看。`);
    } catch (installError) {
      if (mounted.current) {
        setError(describeError(installError));
      }
    } finally {
      if (mounted.current) {
        setBusy(null);
      }
    }
  };

  const handleCreate = async () => {
    const trimmed = name.trim();
    if (!trimmed || !catalog || !selectedForge || busy) {
      return;
    }
    setBusy('create');
    setError(null);
    setNotice(null);
    try {
      const created = await createInstance({
        name: trimmed,
        minecraftVersion: catalog.targetMinecraft,
        forgeVersion: selectedForge,
      });
      if (!mounted.current) {
        return;
      }
      setInstances((previous) => [created, ...previous]);
      setName('');
      setNotice(`已创建独立实例“${created.name}”的目录与元数据；游戏文件尚未安装。`);
    } catch (createError) {
      if (mounted.current) {
        setError(describeError(createError));
      }
    } finally {
      if (mounted.current) {
        setBusy(null);
      }
    }
  };

  const handleLaunch = async (instance: GameInstance) => {
    if (busy) {
      return;
    }
    setBusy(`launch:${instance.id}`);
    setError(null);
    setNotice(null);
    try {
      const status = await launchGame(instance.id);
      if (mounted.current) {
        setNotice(status.message);
      }
    } catch (launchError) {
      if (mounted.current) {
        setError(describeError(launchError));
      }
    } finally {
      if (mounted.current) {
        setBusy(null);
      }
    }
  };

  const handleCopy = async (instance: GameInstance) => {
    if (busy) {
      return;
    }
    setBusy(`copy:${instance.id}`);
    setError(null);
    setNotice(null);
    try {
      const copied = await copyInstance(instance.id);
      if (!mounted.current) {
        return;
      }
      setInstances((previous) => [copied, ...previous]);
      setNotice(`已复制为“${copied.name}” (${copied.id})。`);
    } catch (copyError) {
      if (mounted.current) {
        setError(describeError(copyError));
      }
    } finally {
      if (mounted.current) {
        setBusy(null);
      }
    }
  };

  const handleDelete = async (instance: GameInstance) => {
    if (busy) {
      return;
    }
    setBusy(`delete:${instance.id}`);
    setError(null);
    setNotice(null);
    try {
      const remaining = await deleteInstance(instance.id);
      if (!mounted.current) {
        return;
      }
      setInstances(remaining);
      setConfirmRemove(null);
      setNotice(`已删除实例“${instance.name}”的目录与元数据。`);
    } catch (deleteError) {
      if (mounted.current) {
        setError(describeError(deleteError));
      }
    } finally {
      if (mounted.current) {
        setBusy(null);
      }
    }
  };

  const canCreate = Boolean(catalog && catalog.forgeVersions.length > 0 && selectedForge && name.trim() && !busy);

  return (
    <div className="versions-page">
      <div className="versions-page__header">
        <div>
          <h2>游戏实例</h2>
          <p>从 Mojang 与 Forge 官方目录读取版本，为每个实例创建独立游戏目录与元数据。</p>
        </div>
        <button
          type="button"
          className="btn btn--small"
          onClick={() => {
            void reloadInstances();
            void reloadCatalog();
          }}
          disabled={catalogLoading || instancesLoading || Boolean(busy)}
        >
          <RefreshCw size={14} className={catalogLoading || instancesLoading ? 'spin' : undefined} aria-hidden="true" />
          刷新
        </button>
      </div>

      {notice && (
        <p className="accounts-notice" role="status">
          <Check size={14} aria-hidden="true" />
          <span>{notice}</span>
        </p>
      )}
      {error && (
        <div className="alert accounts-alert" role="alert">
          <AlertTriangle size={16} className="alert__icon" aria-hidden="true" />
          <div className="alert__copy">
            <strong>操作失败</strong>
            <p>{error}</p>
          </div>
        </div>
      )}

      <div className="versions-layout">
        <section className="versions-main" aria-label="实例列表">
          <div className="versions-section-head">
            <h3>已创建实例</h3>
            <span>{instances.length} 个</span>
          </div>

          {instancesError && (
            <div className="alert accounts-alert" role="alert">
              <AlertTriangle size={16} className="alert__icon" aria-hidden="true" />
              <div className="alert__copy">
                <strong>无法读取实例列表</strong>
                <p>{instancesError}</p>
              </div>
              <button type="button" className="btn btn--small" onClick={() => void reloadInstances()}>
                重试
              </button>
            </div>
          )}

          {instancesLoading && instances.length === 0 ? (
            <div className="versions-empty">
              <LoaderCircle size={18} className="spin" aria-hidden="true" />
              <span>正在读取实例目录…</span>
            </div>
          ) : instances.length === 0 ? (
            <div className="versions-empty">
              <Boxes size={22} strokeWidth={1.6} aria-hidden="true" />
              <strong>还没有游戏实例</strong>
              <span>在右侧选择 Forge 版本并创建第一个独立实例。</span>
            </div>
          ) : (
            <div className="instance-list">
              {instances.map((instance) => {
                const copying = busy === `copy:${instance.id}`;
                const removing = busy === `delete:${instance.id}`;
                const confirming = confirmRemove === instance.id;
                const installed = instance.installState === 'installed';
                const job = jobs[instance.id];
                const jobActive = job !== undefined && (job.state === 'running' || job.state === 'queued');
                const jobFailed = job?.state === 'failed';
                return (
                  <article key={instance.id} className="instance-card">
                    <div className="instance-card__head">
                      <span className="instance-card__icon" aria-hidden="true">
                        <Boxes size={18} strokeWidth={1.7} />
                      </span>
                      <div className="instance-card__title">
                        <strong>{instance.name}</strong>
                        <div className="instance-card__tags">
                          <span className="target-tag">Minecraft {instance.minecraftVersion}</span>
                          <span className="target-tag">Forge {instance.loaderVersion}</span>
                          <span className={installed ? 'account-badge account-badge--active' : 'account-badge account-badge--warning'}>
                            {installed ? '游戏文件已安装' : '游戏文件未安装'}
                          </span>
                        </div>
                      </div>
                    </div>
                    <div className="instance-card__path">
                      <HardDrive size={12} aria-hidden="true" />
                      <code>{instance.directory}</code>
                    </div>
                    <div className="account-card__actions">
                      {!installed && (
                        <button
                          type="button"
                          className="btn btn--small"
                          onClick={() => void handleInstall(instance)}
                          disabled={Boolean(busy) || jobActive}
                          title="下载并校验 Minecraft 1.8.9 与 Forge 官方文件"
                        >
                          {busy === `install:${instance.id}` || jobActive ? (
                            <LoaderCircle size={14} className="spin" aria-hidden="true" />
                          ) : (
                            <Download size={14} aria-hidden="true" />
                          )}
                          {jobActive ? '正在安装…' : jobFailed ? '重试安装' : '安装游戏'}
                        </button>
                      )}
                      {installed && (
                        <button
                          type="button"
                          className="btn btn--small"
                          onClick={() => void handleLaunch(instance)}
                          disabled={Boolean(busy)}
                          title="使用当前 Microsoft 账号与已安装的 Forge 1.8.9 启动游戏"
                        >
                          {busy === `launch:${instance.id}` ? (
                            <LoaderCircle size={14} className="spin" aria-hidden="true" />
                          ) : (
                            <Play size={14} aria-hidden="true" />
                          )}
                          {busy === `launch:${instance.id}` ? '正在启动…' : '启动游戏'}
                        </button>
                      )}
                      <button
                        type="button"
                        className="btn btn--small"
                        onClick={() => void handleCopy(instance)}
                        disabled={Boolean(busy) || jobActive}
                      >
                        {copying ? <LoaderCircle size={14} className="spin" aria-hidden="true" /> : <Copy size={14} aria-hidden="true" />}
                        {copying ? '正在复制…' : '复制实例'}
                      </button>
                      {confirming ? (
                        <>
                          <button
                            type="button"
                            className="btn btn--small btn--danger"
                            onClick={() => void handleDelete(instance)}
                            disabled={Boolean(busy)}
                          >
                            <Trash2 size={14} aria-hidden="true" />
                            {removing ? '正在删除…' : '确认删除'}
                          </button>
                          <button
                            type="button"
                            className="btn btn--small btn--ghost"
                            onClick={() => setConfirmRemove(null)}
                            disabled={Boolean(busy)}
                          >
                            取消
                          </button>
                        </>
                      ) : (
                        <button
                          type="button"
                          className="btn btn--small"
                          onClick={() => setConfirmRemove(instance.id)}
                          disabled={Boolean(busy) || jobActive}
                        >
                          <Trash2 size={14} aria-hidden="true" />
                          删除
                        </button>
                      )}
                    </div>
                    {job && (
                      <div className="instance-install">
                        <div className="instance-install__row">
                          <span>{installStageLabel(job.stage)}</span>
                          <span>{job.percent}%</span>
                        </div>
                        <div
                          className="progress-track progress-track--thin"
                          role="progressbar"
                          aria-label={`${instance.name} 安装进度`}
                          aria-valuemin={0}
                          aria-valuemax={100}
                          aria-valuenow={job.percent}
                        >
                          <div
                            className={jobFailed ? 'progress-fill progress-fill--error' : job.state === 'completed' ? 'progress-fill progress-fill--success' : 'progress-fill'}
                            style={{ width: `${Math.max(0, Math.min(100, job.percent))}%` }}
                          />
                        </div>
                        <span className="instance-install__message" role={jobFailed ? 'alert' : 'status'}>
                          {jobFailed ? job.error ?? '安装失败' : job.message}
                        </span>
                      </div>
                    )}
                  </article>
                );
              })}
            </div>
          )}
        </section>

        <aside className="versions-side" aria-label="版本目录与创建实例">
          <section className="versions-catalog">
            <div className="versions-section-head">
              <h3>官方版本目录</h3>
              {catalogLoading && <LoaderCircle size={14} className="spin" aria-hidden="true" />}
            </div>
            {catalogError ? (
              <div className="settings-inline-error" role="alert">
                <AlertTriangle size={14} aria-hidden="true" />
                <span>{catalogError}</span>
              </div>
            ) : catalog ? (
              <>
                <dl className="catalog-stats">
                  <div>
                    <dt>Mojang 最新正式版</dt>
                    <dd>{catalog.latestRelease || '—'}</dd>
                  </div>
                  <div>
                    <dt>Minecraft 版本条目</dt>
                    <dd>{catalog.minecraftVersions.length}</dd>
                  </div>
                  <div>
                    <dt>Forge 1.8.9 构建</dt>
                    <dd>{catalog.forgeVersions.length}</dd>
                  </div>
                  <div>
                    <dt>目标版本</dt>
                    <dd>MC {catalog.targetMinecraft} · Forge {catalog.targetForge}</dd>
                  </div>
                </dl>
                {catalog.warnings.map((warning, index) => (
                  <p key={`${warning}-${index}`} className="settings-inline-warning" role="status">
                    <AlertTriangle size={14} aria-hidden="true" />
                    <span>{warning}</span>
                  </p>
                ))}
              </>
            ) : (
              <div className="settings-empty">
                {catalogLoading ? '正在连接 Mojang / Forge 官方目录…' : '尚未获取官方版本目录。'}
              </div>
            )}
            {catalogError && (
              <button type="button" className="btn btn--small" onClick={() => void reloadCatalog()} disabled={catalogLoading}>
                <RefreshCw size={13} className={catalogLoading ? 'spin' : undefined} aria-hidden="true" />
                重新获取版本目录
              </button>
            )}
          </section>

          <section className="versions-create">
            <h3>创建实例</h3>
            <label className="field">
              <span>实例名称</span>
              <input
                type="text"
                value={name}
                maxLength={48}
                placeholder="例如：PvP · 1.8.9"
                onChange={(event) => {
                  setName(event.target.value);
                  setNotice(null);
                }}
              />
              <small>1–48 个可见字符；将生成独立的安全 ASCII 文件夹 ID。</small>
            </label>
            <label className="field">
              <span>Minecraft 版本</span>
              <select value={catalog?.targetMinecraft ?? '1.8.9'} disabled>
                <option value="1.8.9">Minecraft 1.8.9（当前目标版本）</option>
              </select>
              <small>目录展示真实 Minecraft 列表；当前阶段仅支持创建项目目标版本 1.8.9。</small>
            </label>
            <label className="field">
              <span>Forge 版本</span>
              <select
                value={selectedForge}
                onChange={(event) => {
                  setSelectedForge(event.target.value);
                  setNotice(null);
                }}
                disabled={catalogLoading || catalogError !== null || !catalog || catalog.forgeVersions.length === 0}
              >
                {!catalog || catalog.forgeVersions.length === 0 ? (
                  <option value="">{catalogError ? '官方 Forge 目录不可用' : '正在读取官方 Forge 目录…'}</option>
                ) : (
                  catalog.forgeVersions.map((version) => (
                    <option key={version.fullVersion} value={version.forgeVersion}>
                      {version.fullVersion}
                      {version.forgeVersion === catalog.targetForge ? '（项目目标）' : ''}
                    </option>
                  ))
                )}
              </select>
              <small>选项来自 Forge 官方 Maven 元数据中真实的 1.8.9 构建。</small>
            </label>
            <button
              type="button"
              className="accounts-add-button"
              onClick={() => void handleCreate()}
              disabled={!canCreate}
            >
              {busy === 'create' ? (
                <LoaderCircle size={15} className="spin" aria-hidden="true" />
              ) : (
                <Plus size={15} aria-hidden="true" />
              )}
              {busy === 'create' ? '正在创建实例…' : '创建实例'}
            </button>
            <p className="settings-note">
              <Layers3 size={12} aria-hidden="true" />
              创建只会建立 mods / config / resourcepacks / saves 子目录与实例元数据，并如实标记“游戏文件未安装”，不会伪造 Minecraft/Forge 安装结果。
            </p>
          </section>
        </aside>
      </div>
    </div>
  );
}
