import { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertTriangle,
  Check,
  Cpu,
  HardDrive,
  LoaderCircle,
  MemoryStick,
  RefreshCw,
  RotateCcw,
  Save,
  Settings2,
  TerminalSquare,
} from 'lucide-react';
import type { LucideIcon } from 'lucide-react';
import { describeError } from '../../services/backend';
import { detectJava, fetchSettings, inspectJava, saveSettings } from '../../services/settings';
import type { JavaDetectionResult, JavaRuntime, LauncherSettings, SettingsView } from '../../types/settings';

type TabId = 'general' | 'java' | 'memory' | 'jvm' | 'storage';

const TABS: readonly { id: TabId; label: string; icon: LucideIcon }[] = [
  { id: 'general', label: 'General', icon: Settings2 },
  { id: 'java', label: 'Java', icon: Cpu },
  { id: 'memory', label: 'Memory', icon: MemoryStick },
  { id: 'jvm', label: 'JVM Arguments', icon: TerminalSquare },
  { id: 'storage', label: 'Storage', icon: HardDrive },
];

export function splitArguments(text: string): string[] {
  return text
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter((line) => line.length > 0);
}

export function SettingsPage() {
  const [view, setView] = useState<SettingsView | null>(null);
  const [draft, setDraft] = useState<LauncherSettings | null>(null);
  const [jvmText, setJvmText] = useState('');
  const [tab, setTab] = useState<TabId>('general');
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [java, setJava] = useState<JavaDetectionResult | null>(null);
  const [javaLoading, setJavaLoading] = useState(true);
  const [javaError, setJavaError] = useState<string | null>(null);
  const [manualPath, setManualPath] = useState('');
  const [inspecting, setInspecting] = useState(false);
  const [inspectInfo, setInspectInfo] = useState<string | null>(null);
  const mounted = useRef(true);

  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);

  const refreshJava = useCallback(async () => {
    setJavaLoading(true);
    setJavaError(null);
    try {
      const result = await detectJava();
      if (mounted.current) {
        setJava(result);
      }
    } catch (detectError) {
      if (mounted.current) {
        setJava(null);
        setJavaError(describeError(detectError));
      }
    } finally {
      if (mounted.current) {
        setJavaLoading(false);
      }
    }
  }, []);

  useEffect(() => {
    let disposed = false;
    const load = async () => {
      setLoading(true);
      try {
        const loaded = await fetchSettings();
        if (disposed) {
          return;
        }
        setView(loaded);
        setDraft(loaded.settings);
        setJvmText(loaded.settings.jvmArguments.join('\n'));
        setManualPath(loaded.settings.javaPath ?? '');
        setError(null);
      } catch (loadError) {
        if (!disposed) {
          setError(describeError(loadError));
        }
      } finally {
        if (!disposed) {
          setLoading(false);
        }
      }
    };
    void load();
    void refreshJava();
    return () => {
      disposed = true;
    };
  }, [refreshJava]);

  if (loading && !draft) {
    return (
      <div className="settings-page settings-page--loading">
        <LoaderCircle size={20} className="spin" aria-hidden="true" />
        <span>正在读取启动器设置…</span>
      </div>
    );
  }

  if (!draft) {
    return (
      <div className="settings-page">
        <div className="alert accounts-alert" role="alert">
          <AlertTriangle size={16} className="alert__icon" aria-hidden="true" />
          <div className="alert__copy">
            <strong>无法读取启动器设置</strong>
            <p>{error ?? '请通过真实 Tauri 桌面应用启动并重试。'}</p>
          </div>
          <button
            type="button"
            className="btn btn--small"
            onClick={() => {
              setError(null);
              setLoading(true);
              void fetchSettings()
                .then((loaded) => {
                  setView(loaded);
                  setDraft(loaded.settings);
                  setJvmText(loaded.settings.jvmArguments.join('\n'));
                  setManualPath(loaded.settings.javaPath ?? '');
                })
                .catch((retryError) => setError(describeError(retryError)))
                .finally(() => setLoading(false));
            }}
          >
            重试
          </button>
        </div>
      </div>
    );
  }

  const currentSettings: LauncherSettings = { ...draft, jvmArguments: splitArguments(jvmText) };
  const dirty = view ? JSON.stringify(currentSettings) !== JSON.stringify(view.settings) : false;

  const update = (patch: Partial<LauncherSettings>) => {
    setDraft((previous) => (previous ? { ...previous, ...patch } : previous));
    setNotice(null);
  };

  const selectRuntime = (runtime: JavaRuntime) => {
    update({ javaPath: runtime.path });
    setManualPath(runtime.path);
    setInspectInfo(null);
    setJavaError(null);
  };

  const applyManualPath = async () => {
    const trimmed = manualPath.trim();
    if (!trimmed) {
      setJavaError('请输入 java.exe 的完整绝对路径。');
      return;
    }
    setInspecting(true);
    setJavaError(null);
    setInspectInfo(null);
    try {
      const runtime = await inspectJava(trimmed);
      if (!runtime.java8Compatible) {
        setJavaError(
          `检测到 Java ${runtime.version}（${runtime.vendor} · ${runtime.architecture}），但 Minecraft 1.8.9 需要 Java 8，不能使用该运行时。`,
        );
        return;
      }
      setInspectInfo(`已验证 Java ${runtime.version}（${runtime.vendor} · ${runtime.architecture}），点击“保存设置”后生效。`);
      update({ javaPath: runtime.path });
      setJava((previous) => previous
        ? {
            ...previous,
            runtimes: previous.runtimes.some((item) => item.path === runtime.path)
              ? previous.runtimes
              : [runtime, ...previous.runtimes],
          }
        : previous);
    } catch (inspectError) {
      setJavaError(describeError(inspectError));
    } finally {
      setInspecting(false);
    }
  };

  const handleSave = async () => {
    if (saving) {
      return;
    }
    setSaving(true);
    setError(null);
    setNotice(null);
    try {
      const saved = await saveSettings(currentSettings);
      if (!mounted.current) {
        return;
      }
      setView(saved);
      setDraft(saved.settings);
      setJvmText(saved.settings.jvmArguments.join('\n'));
      setManualPath(saved.settings.javaPath ?? '');
      setNotice('设置已保存到启动器配置目录的 settings.json。');
      void refreshJava();
    } catch (saveError) {
      if (mounted.current) {
        setError(describeError(saveError));
      }
    } finally {
      if (mounted.current) {
        setSaving(false);
      }
    }
  };

  const discard = () => {
    if (!view) {
      return;
    }
    setDraft(view.settings);
    setJvmText(view.settings.jvmArguments.join('\n'));
    setManualPath(view.settings.javaPath ?? '');
    setError(null);
    setInspectInfo(null);
    setNotice('已放弃未保存的修改。');
  };

  const selectedJavaLabel = draft.javaPath ?? '自动选择兼容的 Java 8';
  const previewArguments = [`-Xms${draft.minMemoryMb}M`, `-Xmx${draft.maxMemoryMb}M`, ...splitArguments(jvmText)];

  return (
    <div className="settings-page">
      <div className="settings-page__header">
        <div>
          <h2>启动器设置</h2>
          <p>所有设置通过 Rust 校验并真实保存到本地；尚未接入启动流程的选项会明确标注用途。</p>
        </div>
      </div>

      {view?.warning && (
        <div className="settings-warning" role="status">
          <AlertTriangle size={15} aria-hidden="true" />
          <span>{view.warning}</span>
        </div>
      )}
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
            <strong>设置操作失败</strong>
            <p>{error}</p>
          </div>
        </div>
      )}

      <div className="settings-layout">
        <nav className="settings-tabs" aria-label="设置分类">
          {TABS.map((item) => {
            const Icon = item.icon;
            return (
              <button
                key={item.id}
                type="button"
                className={tab === item.id ? 'settings-tab settings-tab--active' : 'settings-tab'}
                aria-current={tab === item.id ? 'page' : undefined}
                onClick={() => setTab(item.id)}
              >
                <Icon size={16} strokeWidth={1.7} aria-hidden="true" />
                <span>{item.label}</span>
              </button>
            );
          })}
        </nav>

        <section className="settings-panel" aria-label={TABS.find((item) => item.id === tab)?.label}>
          {tab === 'general' && (
            <div className="settings-section">
              <header>
                <h3>General</h3>
                <p>游戏窗口尺寸与常规行为。语言保持简体中文；实例选择将在 Versions 接入后启用。</p>
              </header>
              <div className="settings-grid settings-grid--two">
                <label className="field">
                  <span>游戏窗口宽度</span>
                  <input
                    type="number"
                    min={320}
                    max={7680}
                    step={1}
                    value={draft.windowWidth}
                    onChange={(event) => update({ windowWidth: Number(event.target.value) })}
                  />
                  <small>范围 320–7680 逻辑像素</small>
                </label>
                <label className="field">
                  <span>游戏窗口高度</span>
                  <input
                    type="number"
                    min={240}
                    max={4320}
                    step={1}
                    value={draft.windowHeight}
                    onChange={(event) => update({ windowHeight: Number(event.target.value) })}
                  />
                  <small>范围 240–4320 逻辑像素</small>
                </label>
              </div>
              <div className="settings-info-row">
                <span>启动器语言</span>
                <strong>简体中文</strong>
              </div>
              <p className="settings-note">窗口尺寸和默认 JVM 参数已真实持久化，供后续游戏启动阶段（Phase 4）使用；当前不会自行启动 Minecraft。</p>
            </div>
          )}

          {tab === 'java' && (
            <div className="settings-section">
              <header className="settings-section__split">
                <div>
                  <h3>Java Runtime</h3>
                  <p>Minecraft 1.8.9 必须使用 64 位 Java 8。检测会真实执行所选 java.exe -version。</p>
                </div>
                <button type="button" className="btn btn--small" onClick={() => void refreshJava()} disabled={javaLoading}>
                  <RefreshCw size={14} className={javaLoading ? 'spin' : undefined} aria-hidden="true" />
                  重新检测
                </button>
              </header>

              {javaError && (
                <p className="settings-inline-error" role="alert">
                  <AlertTriangle size={14} aria-hidden="true" />
                  <span>{javaError}</span>
                </p>
              )}
              {java?.warning && (
                <p className="settings-inline-warning" role="status">
                  <AlertTriangle size={14} aria-hidden="true" />
                  <span>{java.warning}</span>
                </p>
              )}

              <button
                type="button"
                className={draft.javaPath === null ? 'java-option java-option--selected' : 'java-option'}
                onClick={() => {
                  update({ javaPath: null });
                  setManualPath('');
                  setInspectInfo(null);
                  setJavaError(null);
                }}
              >
                <span className="java-option__radio" aria-hidden="true" />
                <span className="java-option__copy">
                  <strong>自动选择兼容的 Java 8</strong>
                  <small>{java?.selectedPath ? `当前检测到：${java.selectedPath}` : '未检测到兼容运行时'}</small>
                </span>
              </button>

              {javaLoading && !java ? (
                <div className="settings-empty">
                  <LoaderCircle size={17} className="spin" aria-hidden="true" />
                  <span>正在检测本机 Java 运行时…</span>
                </div>
              ) : java && java.runtimes.length > 0 ? (
                <div className="java-list">
                  {java.runtimes.map((runtime) => {
                    const selected = draft.javaPath === runtime.path;
                    return (
                      <article
                        key={runtime.path}
                        className={selected ? 'java-option java-option--selected' : 'java-option java-option--static'}
                      >
                        <span className="java-option__copy">
                          <span className="java-option__title">
                            <strong>
                              {runtime.vendor} {runtime.version}
                            </strong>
                            <span className={runtime.java8Compatible ? 'account-badge account-badge--active' : 'account-badge account-badge--warning'}>
                              {runtime.java8Compatible ? '兼容 MC 1.8.9' : '不兼容 1.8.9'}
                            </span>
                          </span>
                          <small>{runtime.architecture} · {runtime.path}</small>
                        </span>
                        <button
                          type="button"
                          className="btn btn--small"
                          disabled={!runtime.java8Compatible || selected}
                          onClick={() => selectRuntime(runtime)}
                        >
                          {selected ? '已选择' : runtime.java8Compatible ? '使用' : '不可用'}
                        </button>
                      </article>
                    );
                  })}
                </div>
              ) : (
                <div className="settings-empty">
                  <span>未在 JAVA_HOME、PATH 或常见 JDK 目录中发现 Java；可手动指定 java.exe。</span>
                </div>
              )}

              <div className="settings-manual-java">
                <label className="field">
                  <span>手动指定 java.exe 路径</span>
                  <input
                    type="text"
                    value={manualPath}
                    placeholder="例如 D:\\JDK8\\bin\\java.exe"
                    onChange={(event) => {
                      setManualPath(event.target.value);
                      setInspectInfo(null);
                      setJavaError(null);
                    }}
                  />
                </label>
                <button
                  type="button"
                  className="btn btn--secondary"
                  onClick={() => void applyManualPath()}
                  disabled={inspecting || manualPath.trim().length === 0}
                >
                  {inspecting ? <LoaderCircle size={14} className="spin" aria-hidden="true" /> : <Cpu size={14} aria-hidden="true" />}
                  {inspecting ? '正在验证…' : '验证并选择'}
                </button>
              </div>
              {inspectInfo && (
                <p className="settings-inline-success" role="status">
                  <Check size={14} aria-hidden="true" />
                  <span>{inspectInfo}</span>
                </p>
              )}
              <p className="settings-note">当前选择：{selectedJavaLabel}。修改路径后需点击“保存设置”；后端会在保存时再次验证 Java 8 兼容性。</p>
            </div>
          )}

          {tab === 'memory' && (
            <div className="settings-section">
              <header>
                <h3>Memory</h3>
                <p>设置 Minecraft 的初始堆（-Xms）与最大堆（-Xmx）。</p>
              </header>
              <div className="settings-grid settings-grid--two">
                <label className="field">
                  <span>最小内存 (MB)</span>
                  <input
                    type="number"
                    min={256}
                    max={131072}
                    step={256}
                    value={draft.minMemoryMb}
                    onChange={(event) => update({ minMemoryMb: Number(event.target.value) })}
                  />
                  <small>范围 256–131072 MB</small>
                </label>
                <label className="field">
                  <span>最大内存 (MB)</span>
                  <input
                    type="number"
                    min={256}
                    max={131072}
                    step={256}
                    value={draft.maxMemoryMb}
                    onChange={(event) => update({ maxMemoryMb: Number(event.target.value) })}
                  />
                  <small>最大内存必须不小于最小内存</small>
                </label>
              </div>
              <div className="memory-preview">
                <span>内存预览</span>
                <strong>{draft.minMemoryMb} MB 初始 / {draft.maxMemoryMb} MB 最大</strong>
              </div>
              <p className="settings-note">内存值由 Rust 后端做范围与大小关系校验；建议为 Windows 系统和其他程序保留足够内存。</p>
            </div>
          )}

          {tab === 'jvm' && (
            <div className="settings-section">
              <header>
                <h3>JVM Arguments</h3>
                <p>每行一个自定义 JVM 参数。后端会拒绝 Java Agent、@argfile、-jar、-XX:OnError 等危险参数。</p>
              </header>
              <label className="field">
                <span>自定义 JVM 参数</span>
                <textarea
                  rows={6}
                  value={jvmText}
                  spellCheck={false}
                  placeholder={'-XX:+UseG1GC\n-Dspyglass.optimization=true'}
                  onChange={(event) => {
                    setJvmText(event.target.value);
                    setNotice(null);
                  }}
                />
              </label>
              <div className="settings-actions-row">
                <button
                  type="button"
                  className="btn btn--small"
                  onClick={() => {
                    setJvmText('');
                    setNotice(null);
                  }}
                >
                  <RotateCcw size={13} aria-hidden="true" />
                  恢复默认参数（清空自定义）
                </button>
              </div>
              <div className="jvm-preview">
                <span className="jvm-preview__label">启动参数预览（结构化参数，非 Shell 字符串；尚未启动游戏）</span>
                <div className="jvm-preview__args">
                  {previewArguments.map((argument, index) => (
                    <code key={`${argument}-${index}`}>{argument}</code>
                  ))}
                </div>
              </div>
            </div>
          )}

          {tab === 'storage' && (
            <div className="settings-section">
              <header>
                <h3>Storage</h3>
                <p>自定义游戏目录与资源缓存目录。留空时使用下方默认目录；路径必须是绝对路径且不能包含 .. 或符号链接。启动游戏时实际使用该游戏目录，新安装的资源索引与对象会写入该资源缓存目录。</p>
              </header>
              <label className="field">
                <span>游戏根目录</span>
                <input
                  type="text"
                  value={draft.gameDirectory ?? ''}
                  placeholder={view?.defaultGameDirectory ?? ''}
                  onChange={(event) => update({ gameDirectory: event.target.value.trim() ? event.target.value : null })}
                />
                <small>留空使用默认并作为游戏运行目录（--gameDir）：{view?.defaultGameDirectory}</small>
              </label>
              <label className="field">
                <span>资源缓存目录</span>
                <input
                  type="text"
                  value={draft.cacheDirectory ?? ''}
                  placeholder={view?.defaultCacheDirectory ?? ''}
                  onChange={(event) => update({ cacheDirectory: event.target.value.trim() ? event.target.value : null })}
                />
                <small>留空使用默认（新安装的资产与 Forge 缓存写入此目录，旧实例仍可使用实例内已有资源）：{view?.defaultCacheDirectory}</small>
              </label>
              <p className="settings-note">目录设置将用于后续的 Minecraft 实例、资源下载与缓存；当前阶段不会下载或改写其中的游戏文件。</p>
            </div>
          )}
        </section>
      </div>

      <div className="settings-footer">
        <span className="settings-footer__status">
          {dirty ? '有未保存的更改' : '设置已同步'}
        </span>
        <div className="settings-footer__actions">
          <button type="button" className="btn btn--small btn--ghost" onClick={discard} disabled={!dirty || saving}>
            放弃更改
          </button>
          <button
            type="button"
            className="settings-save-button"
            onClick={() => void handleSave()}
            disabled={saving || !dirty}
          >
            {saving ? <LoaderCircle size={15} className="spin" aria-hidden="true" /> : <Save size={15} aria-hidden="true" />}
            {saving ? '正在保存…' : '保存设置'}
          </button>
        </div>
      </div>
    </div>
  );
}
