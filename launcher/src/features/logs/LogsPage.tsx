import { useEffect, useMemo, useState } from 'react';
import { AlertTriangle, FileText, FolderOpen, LoaderCircle, RefreshCw } from 'lucide-react';
import { describeError } from '../../services/backend';
import { fetchLogs, readLog, revealLog } from '../../services/logs';
import type { LogCategory, LogFileEntry, LogReadResult } from '../../types/logs';

type LogFilter = 'all' | LogCategory;

const CATEGORY_TABS: readonly { id: LogFilter; label: string }[] = [
  { id: 'all', label: '全部' },
  { id: 'launcher', label: '启动器' },
  { id: 'install', label: '安装' },
  { id: 'game', label: '游戏' },
  { id: 'crash', label: '崩溃报告' },
];

const CATEGORY_LABELS: Record<string, string> = {
  launcher: '启动器',
  install: '安装',
  game: '游戏输出',
  crash: '崩溃报告',
};

const POLL_INTERVAL_MS = 3000;

export function formatLogBytes(value: number): string {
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

export function formatLogTimestamp(ms: number): string {
  if (!Number.isFinite(ms) || ms <= 0) return '—';
  return new Date(ms).toLocaleString('zh-CN', { hour12: false });
}

function fileNameOf(entry: LogFileEntry): string {
  return entry.relativePath.split(/[\\/]/).pop() ?? entry.relativePath;
}

export function describeLogTitle(entry: LogFileEntry): string {
  const fileName = fileNameOf(entry);
  switch (entry.category) {
    case 'launcher':
      return fileName === 'launcher.log.1' ? '启动器运行日志（上一份）' : '启动器运行日志';
    case 'install':
      return '安装日志';
    case 'game':
      return '游戏输出日志';
    case 'crash':
      return `崩溃报告 · ${fileName.replace(/^crash-/, '').replace(/\.txt$/, '')}`;
    default:
      return entry.title;
  }
}

export function describeLogCategory(category: string): string {
  return CATEGORY_LABELS[category] ?? category;
}

export function LogsPage() {
  const [entries, setEntries] = useState<LogFileEntry[]>([]);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [listError, setListError] = useState<string | null>(null);
  const [category, setCategory] = useState<LogFilter>('all');
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [reloadToken, setReloadToken] = useState(0);
  const [detail, setDetail] = useState<LogReadResult | null>(null);
  const [reading, setReading] = useState(false);
  const [readError, setReadError] = useState<string | null>(null);
  const [revealPending, setRevealPending] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);

  const refreshList = async (manual: boolean) => {
    if (manual) setRefreshing(true);
    try {
      const next = await fetchLogs();
      setEntries(next);
      setListError(null);
    } catch (error) {
      setListError(describeError(error));
    } finally {
      setLoading(false);
      if (manual) setRefreshing(false);
    }
  };

  useEffect(() => {
    void refreshList(false);
    const timer = window.setInterval(() => void refreshList(false), POLL_INTERVAL_MS);
    return () => window.clearInterval(timer);
    // The interval intentionally captures setters only; manual refreshes reuse the same loader.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const visibleEntries = useMemo(
    () => (category === 'all' ? entries : entries.filter((entry) => entry.category === category)),
    [entries, category],
  );

  useEffect(() => {
    setSelectedId((previous) => (
      visibleEntries.some((entry) => entry.id === previous) ? previous : visibleEntries[0]?.id ?? null
    ));
  }, [visibleEntries]);

  const selectedEntry = visibleEntries.find((entry) => entry.id === selectedId) ?? null;
  const selectedVersion = selectedEntry
    ? `${selectedEntry.id}|${selectedEntry.sizeBytes}|${selectedEntry.modifiedAtMs}`
    : '';

  useEffect(() => {
    setNotice(null);
    setActionError(null);
    if (!selectedEntry) {
      setDetail(null);
      setReading(false);
      setReadError(null);
      return;
    }
    let cancelled = false;
    setReading(true);
    setReadError(null);
    setDetail(null);
    readLog(selectedEntry.id)
      .then((result) => {
        if (cancelled) return;
        setDetail(result);
        setReading(false);
      })
      .catch((error: unknown) => {
        if (cancelled) return;
        setDetail(null);
        setReadError(describeError(error));
        setReading(false);
      });
    return () => {
      cancelled = true;
    };
    // `selectedVersion` captures the selected id, size and modification time.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [selectedVersion, reloadToken]);

  const handleRefresh = () => {
    setReloadToken((value) => value + 1);
    void refreshList(true);
  };

  const handleReveal = async (entryId: string | null) => {
    setRevealPending(true);
    setNotice(null);
    setActionError(null);
    try {
      await revealLog(entryId);
      setNotice(entryId ? '已请求在资源管理器中显示所选日志。' : '已请求打开启动器日志文件夹。');
    } catch (error) {
      setActionError(describeError(error));
    } finally {
      setRevealPending(false);
    }
  };

  const hasEntries = entries.length > 0;

  return (
    <div className="logs-page">
      <div className="versions-page__header">
        <div>
          <h2>日志与崩溃报告</h2>
          <p>查看启动器运行、游戏安装、游戏输出与崩溃报告；内容直接读取自受管数据目录中的真实文件。</p>
        </div>
        <div className="logs-actions">
          <button
            type="button"
            className="btn btn--small btn--secondary"
            onClick={() => void handleReveal(null)}
            disabled={revealPending}
          >
            <FolderOpen size={14} aria-hidden="true" />
            打开日志文件夹
          </button>
          <button type="button" className="btn btn--small" onClick={handleRefresh} disabled={refreshing}>
            <RefreshCw size={14} className={refreshing ? 'spin' : undefined} aria-hidden="true" />
            刷新
          </button>
        </div>
      </div>

      {listError && (
        <div className="alert accounts-alert" role="alert">
          <AlertTriangle size={16} className="alert__icon" aria-hidden="true" />
          <div className="alert__copy">
            <strong>无法读取日志列表</strong>
            <p>{listError}</p>
          </div>
        </div>
      )}

      {actionError && (
        <div className="alert accounts-alert" role="alert">
          <AlertTriangle size={16} className="alert__icon" aria-hidden="true" />
          <div className="alert__copy">
            <strong>无法打开日志位置</strong>
            <p>{actionError}</p>
          </div>
        </div>
      )}
      {notice && <p className="logs-notice" role="status">{notice}</p>}

      <div className="logs-tabs" role="group" aria-label="日志分类筛选">
        {CATEGORY_TABS.map((tab) => {
          const count = tab.id === 'all' ? entries.length : entries.filter((entry) => entry.category === tab.id).length;
          const active = category === tab.id;
          return (
            <button
              key={tab.id}
              type="button"
              className={active ? 'logs-tab logs-tab--active' : 'logs-tab'}
              aria-pressed={active}
              aria-label={`筛选：${tab.label}`}
              onClick={() => setCategory(tab.id)}
            >
              <span>{tab.label}</span>
              <span className="logs-tab__count">{count}</span>
            </button>
          );
        })}
      </div>

      {loading ? (
        <div className="versions-empty logs-loading" role="status">
          <LoaderCircle size={22} className="spin" aria-hidden="true" />
          <strong>正在读取日志列表…</strong>
        </div>
      ) : !hasEntries ? (
        <div className="versions-empty logs-empty">
          <FileText size={22} strokeWidth={1.6} aria-hidden="true" />
          <strong>{listError ? '暂时无法读取日志列表' : '还没有日志文件'}</strong>
          <span>
            {listError
              ? '请确认启动器后端可用后点击“刷新”重试。'
              : '启动启动器、安装游戏或运行游戏后，真实日志与崩溃报告会出现在这里。'}
          </span>
          <button type="button" className="btn btn--small" onClick={handleRefresh} disabled={refreshing}>
            <RefreshCw size={13} className={refreshing ? 'spin' : undefined} aria-hidden="true" />
            重试
          </button>
        </div>
      ) : (
        <div className="logs-layout">
          <section className="logs-panel logs-list-panel" aria-label="日志文件列表">
            <div className="versions-section-head">
              <h3>日志文件</h3>
              <span>{visibleEntries.length} / {entries.length} 个文件</span>
            </div>
            {visibleEntries.length === 0 ? (
              <div className="versions-empty logs-filter-empty">
                <FileText size={20} strokeWidth={1.6} aria-hidden="true" />
                <strong>此分类下暂无日志</strong>
                <span>切换到其他分类，或等待新的日志产生后刷新。</span>
              </div>
            ) : (
              <div className="logs-list">
                {visibleEntries.map((entry) => {
                  const active = entry.id === selectedId;
                  const fileName = fileNameOf(entry);
                  return (
                    <button
                      key={entry.id}
                      type="button"
                      className={active ? 'logs-entry logs-entry--active' : 'logs-entry'}
                      aria-pressed={active}
                      onClick={() => setSelectedId(entry.id)}
                    >
                      <span className={`logs-entry__icon logs-entry__icon--${entry.category}`} aria-hidden="true">
                        <FileText size={16} strokeWidth={1.7} />
                      </span>
                      <span className="logs-entry__body">
                        <span className="logs-entry__title">{describeLogTitle(entry)}</span>
                        <span className="logs-entry__meta">
                          {entry.instanceName ?? describeLogCategory(entry.category)} · {fileName}
                        </span>
                        <span className="logs-entry__sub">
                          {formatLogBytes(entry.sizeBytes)} · {formatLogTimestamp(entry.modifiedAtMs)}
                        </span>
                      </span>
                    </button>
                  );
                })}
              </div>
            )}
          </section>

          <section className="logs-panel logs-viewer" aria-label="日志内容">
            {selectedEntry ? (
              <>
                <div className="logs-viewer__head">
                  <div className="logs-viewer__heading">
                    <h3>{describeLogTitle(selectedEntry)}</h3>
                    <p>
                      {selectedEntry.instanceName ? `${selectedEntry.instanceName} · ` : ''}
                      {selectedEntry.relativePath}
                    </p>
                  </div>
                  <button
                    type="button"
                    className="btn btn--small btn--secondary"
                    onClick={() => void handleReveal(selectedEntry.id)}
                    disabled={revealPending}
                  >
                    <FolderOpen size={14} aria-hidden="true" />
                    在文件夹中显示
                  </button>
                </div>
                <div className="logs-viewer__meta">
                  <span>大小 {formatLogBytes(selectedEntry.sizeBytes)}</span>
                  <span>修改于 {formatLogTimestamp(selectedEntry.modifiedAtMs)}</span>
                </div>
                {detail?.truncated && (
                  <div className="logs-truncated-banner" role="status">
                    日志文件较大，仅显示最后 128 KiB 的内容；更早的内容请使用“在文件夹中显示”打开原文件查看。
                  </div>
                )}
                {reading ? (
                  <div className="logs-viewer__state" role="status">
                    <LoaderCircle size={18} className="spin" aria-hidden="true" />
                    正在读取日志内容…
                  </div>
                ) : readError ? (
                  <div className="alert accounts-alert logs-read-error" role="alert">
                    <AlertTriangle size={16} className="alert__icon" aria-hidden="true" />
                    <div className="alert__copy">
                      <strong>读取日志失败</strong>
                      <p>{readError}</p>
                    </div>
                  </div>
                ) : detail ? (
                  detail.content.length > 0 ? (
                    <pre className="logs-viewer__content" tabIndex={0} aria-label="日志内容">{detail.content}</pre>
                  ) : (
                    <div className="logs-viewer__state">该日志文件当前为空。</div>
                  )
                ) : null}
              </>
            ) : (
              <div className="logs-viewer__state">请选择左侧的日志文件以查看内容。</div>
            )}
          </section>
        </div>
      )}
    </div>
  );
}
