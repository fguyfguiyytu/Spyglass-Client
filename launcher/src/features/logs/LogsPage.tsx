import { useEffect, useMemo, useRef, useState } from 'react';
import { AlertTriangle, Download, FileText, FolderOpen, LoaderCircle, RefreshCw, Search } from 'lucide-react';
import { describeError } from '../../services/backend';
import { exportLogs, fetchLogs, readLog, revealLog } from '../../services/logs';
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

type LevelFilter = 'all' | 'ERROR' | 'WARN' | 'INFO';

const POLL_INTERVAL_MS = 3000;
const FOLLOW_INTERVAL_MS = 1000;

const LEVEL_FILTERS: readonly { id: LevelFilter; label: string }[] = [
  { id: 'all', label: '全部级别' },
  { id: 'ERROR', label: '错误 ERROR' },
  { id: 'WARN', label: '警告 WARN' },
  { id: 'INFO', label: '信息 INFO' },
];

export function classifyLogLine(line: string): Exclude<LevelFilter, 'all'> | 'OTHER' {
  if (/\b(ERROR|SEVERE|FATAL|EXCEPTION)\b/i.test(line)) return 'ERROR';
  if (/\b(WARN|WARNING)\b/i.test(line)) return 'WARN';
  if (/\b(INFO|DEBUG|TRACE)\b/i.test(line)) return 'INFO';
  return 'OTHER';
}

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
  const [fileQuery, setFileQuery] = useState('');
  const [contentQuery, setContentQuery] = useState('');
  const [levelFilter, setLevelFilter] = useState<LevelFilter>('all');
  const [follow, setFollow] = useState(false);
  const [followTick, setFollowTick] = useState(0);
  const [exporting, setExporting] = useState(false);
  const viewerRef = useRef<HTMLPreElement | null>(null);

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

  const visibleEntries = useMemo(() => {
    const query = fileQuery.trim().toLowerCase();
    return entries.filter((entry) => {
      if (category !== 'all' && entry.category !== category) return false;
      if (!query) return true;
      return [
        describeLogTitle(entry),
        entry.title,
        entry.instanceName ?? '',
        entry.relativePath,
        describeLogCategory(entry.category),
      ].some((value) => value.toLowerCase().includes(query));
    });
  }, [entries, category, fileQuery]);

  useEffect(() => {
    setSelectedId((previous) => (
      visibleEntries.some((entry) => entry.id === previous) ? previous : visibleEntries[0]?.id ?? null
    ));
  }, [visibleEntries]);

  const selectedEntry = visibleEntries.find((entry) => entry.id === selectedId) ?? null;
  const selectedVersion = selectedEntry
    ? `${selectedEntry.id}|${selectedEntry.sizeBytes}|${selectedEntry.modifiedAtMs}`
    : '';
  const selectedEntryId = selectedEntry?.id ?? '';

  useEffect(() => {
    setNotice(null);
    setActionError(null);
    setContentQuery('');
    setLevelFilter('all');
  }, [selectedEntryId]);

  useEffect(() => {
    if (!selectedEntry) {
      setDetail(null);
      setReading(false);
      setReadError(null);
      return;
    }
    let cancelled = false;
    setReading(true);
    setReadError(null);
    setDetail((previous) => (previous && previous.entry.id === selectedEntry.id ? previous : null));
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
    // `selectedEntryId` and `follow` capture the current selection; `followTick` triggers background reads.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [selectedVersion, reloadToken, followTick]);

  useEffect(() => {
    if (!follow || !selectedEntryId) return;
    const timer = window.setInterval(() => setFollowTick((value) => value + 1), FOLLOW_INTERVAL_MS);
    return () => window.clearInterval(timer);
  }, [follow, selectedEntryId]);

  const currentDetail = detail && selectedEntry && detail.entry.id === selectedEntry.id ? detail : null;

  const parsedLines = useMemo(() => {
    if (!currentDetail) return [];
    const lines = currentDetail.content.split('\n');
    const query = contentQuery.trim().toLowerCase();
    return lines
      .map((line, index) => ({ line, index, level: classifyLogLine(line) }))
      .filter((item) => {
        if (levelFilter !== 'all' && item.level !== levelFilter) return false;
        if (query && !item.line.toLowerCase().includes(query)) return false;
        return true;
      });
  }, [currentDetail, contentQuery, levelFilter]);

  const totalLineCount = currentDetail ? currentDetail.content.split('\n').length : 0;
  const contentFiltered = contentQuery.trim().length > 0 || levelFilter !== 'all';
  const filteredContent = useMemo(() => parsedLines.map((item) => item.line).join('\n'), [parsedLines]);

  useEffect(() => {
    if (follow && viewerRef.current && currentDetail) {
      viewerRef.current.scrollTop = viewerRef.current.scrollHeight;
    }
  }, [follow, currentDetail, filteredContent]);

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

  const handleExport = async (entryId: string | null) => {
    setExporting(true);
    setNotice(null);
    setActionError(null);
    try {
      const result = await exportLogs(entryId);
      setNotice(`已导出 ${result.includedFiles} 个日志到 ${result.relativePath}（${formatLogBytes(result.sizeBytes)}）。`);
    } catch (error) {
      setActionError(describeError(error));
    } finally {
      setExporting(false);
    }
  };

  const toggleFollow = () => {
    setFollow((previous) => {
      if (!previous) setFollowTick((value) => value + 1);
      return !previous;
    });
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
          <button
            type="button"
            className="btn btn--small btn--secondary"
            onClick={() => void handleExport(null)}
            disabled={exporting || loading || !hasEntries}
          >
            <Download size={14} aria-hidden="true" />
            导出全部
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

      <div className="logs-filter-row">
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
        <label className="logs-search">
          <Search size={13} aria-hidden="true" />
          <input
            type="search"
            aria-label="搜索日志文件"
            placeholder="搜索文件名、实例或路径"
            value={fileQuery}
            onChange={(event) => setFileQuery(event.target.value)}
          />
        </label>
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
                <strong>{fileQuery.trim() ? '没有匹配的日志' : '此分类下暂无日志'}</strong>
                <span>
                  {fileQuery.trim()
                    ? '尝试其他关键词，或清空搜索框后查看全部日志。'
                    : '切换到其他分类，或等待新的日志产生后刷新。'}
                </span>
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
                  {currentDetail && (
                    <span>
                      {contentFiltered ? `显示 ${parsedLines.length} / ${totalLineCount} 行` : `共 ${totalLineCount} 行`}
                    </span>
                  )}
                  {reading && currentDetail && (
                    <span className="logs-refreshing">
                      <LoaderCircle size={11} className="spin" aria-hidden="true" />
                      更新中…
                    </span>
                  )}
                </div>
                <div className="logs-viewer__tools">
                  <label className="logs-search logs-search--viewer">
                    <Search size={13} aria-hidden="true" />
                    <input
                      type="search"
                      aria-label="搜索当前日志内容"
                      placeholder="搜索当前日志内容"
                      value={contentQuery}
                      onChange={(event) => setContentQuery(event.target.value)}
                    />
                  </label>
                  <select
                    className="logs-level-select"
                    aria-label="日志级别筛选"
                    value={levelFilter}
                    onChange={(event) => setLevelFilter(event.target.value as LevelFilter)}
                  >
                    {LEVEL_FILTERS.map((option) => (
                      <option key={option.id} value={option.id}>{option.label}</option>
                    ))}
                  </select>
                  <button
                    type="button"
                    className={follow ? 'btn btn--small logs-follow logs-follow--active' : 'btn btn--small logs-follow'}
                    aria-pressed={follow}
                    onClick={toggleFollow}
                  >
                    <span className="logs-live-dot" aria-hidden="true" />
                    {follow ? '实时跟随中' : '实时跟随'}
                  </button>
                  <button
                    type="button"
                    className="btn btn--small btn--secondary"
                    onClick={() => void handleExport(selectedEntry.id)}
                    disabled={exporting}
                  >
                    <Download size={14} aria-hidden="true" />
                    导出
                  </button>
                </div>
                {currentDetail?.truncated && (
                  <div className="logs-truncated-banner" role="status">
                    日志文件较大，仅显示最后 128 KiB 的内容；更早的内容请使用“在文件夹中显示”打开原文件查看。
                  </div>
                )}
                {readError ? (
                  <div className="alert accounts-alert logs-read-error" role="alert">
                    <AlertTriangle size={16} className="alert__icon" aria-hidden="true" />
                    <div className="alert__copy">
                      <strong>读取日志失败</strong>
                      <p>{readError}</p>
                    </div>
                  </div>
                ) : currentDetail ? (
                  currentDetail.content.length === 0 ? (
                    <div className="logs-viewer__state">该日志文件当前为空。</div>
                  ) : parsedLines.length === 0 ? (
                    <div className="logs-viewer__state">当前筛选条件下没有匹配的日志行。</div>
                  ) : (
                    <pre ref={viewerRef} className="logs-viewer__content" tabIndex={0} aria-label="日志文本内容">{filteredContent}</pre>
                  )
                ) : reading ? (
                  <div className="logs-viewer__state" role="status">
                    <LoaderCircle size={18} className="spin" aria-hidden="true" />
                    正在读取日志内容…
                  </div>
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
