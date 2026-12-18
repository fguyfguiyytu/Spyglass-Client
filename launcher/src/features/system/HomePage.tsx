import { useEffect, useState } from 'react';
import {
  ArrowUpRight,
  Boxes,
  CircleUserRound,
  Crosshair,
  LoaderCircle,
  LockKeyhole,
  Play,
  RefreshCw,
  Swords,
  WifiOff,
} from 'lucide-react';
import { BrandMark } from '../../components/BrandMark';
import { navigate } from '../../app/router';
import { describeError } from '../../services/backend';
import { fetchGameStatus, launchGame } from '../../services/launcher';
import type { BackendStatus } from '../../types/backend';
import type { GameStatus } from '../../types/launcher';

interface HomePageProps {
  status: BackendStatus & { loading: boolean; refreshing: boolean };
  onRefresh: () => void;
}

export function HomePage({ status, onRefresh }: HomePageProps) {
  const { appInfo, ping, roundTripMs, error, loading, refreshing } = status;
  const online = Boolean(appInfo && ping && !error);
  const targetMinecraft = appInfo?.targetMinecraft ?? '1.8.9';
  const targetForge = appInfo?.targetForge ?? '11.15.1.2318';
  const targetJava = appInfo?.targetJava ?? 'Java 8 (JDK)';
  const [game, setGame] = useState<GameStatus | null>(null);
  const [launching, setLaunching] = useState(false);
  const [launchError, setLaunchError] = useState<string | null>(null);

  useEffect(() => {
    let disposed = false;
    const refreshGame = async () => {
      try {
        const next = await fetchGameStatus();
        if (!disposed) {
          setGame(next);
        }
      } catch {
        // The launcher status is optional on non-Tauri browser previews.
      }
    };
    void refreshGame();
    const timer = window.setInterval(() => void refreshGame(), 1500);
    return () => {
      disposed = true;
      window.clearInterval(timer);
    };
  }, []);

  const running = game?.state === 'running';
  const launchDisabled = launching || running || Boolean(error);
  const handleLaunch = async () => {
    if (launchDisabled) {
      return;
    }
    setLaunching(true);
    setLaunchError(null);
    try {
      const next = await launchGame();
      setGame(next);
    } catch (launchFailure) {
      setLaunchError(describeError(launchFailure));
    } finally {
      setLaunching(false);
    }
  };

  return (
    <div className="launchpad">
      <div className="launchpad__main">
        {error && (
          <div className="alert" role="alert">
            <WifiOff className="alert__icon" size={17} aria-hidden="true" />
            <div className="alert__copy">
              <strong>Rust 后端尚未连接</strong>
              <p>{error}</p>
            </div>
            <button
              type="button"
              className="alert__retry"
              onClick={onRefresh}
              disabled={refreshing}
            >
              <RefreshCw size={13} className={refreshing ? 'spin' : undefined} aria-hidden="true" />
              重试
            </button>
          </div>
        )}

        <div className="launchpad__header">
          <h2 className="launchpad__greeting">欢迎回来</h2>
        </div>

        <section className="launch-hero" aria-label="游戏启动">
          <div className="launch-hero__ambient" aria-hidden="true" />
          <div className="launch-hero__tile launch-hero__tile--left" aria-hidden="true">
            <Crosshair size={46} strokeWidth={1.2} />
          </div>
          <div className="launch-hero__tile launch-hero__tile--right" aria-hidden="true">
            <Swords size={44} strokeWidth={1.2} />
          </div>

          <button
            type="button"
            className="launch-button"
            disabled={launchDisabled}
            onClick={() => void handleLaunch()}
            title={
              error
                ? '启动器后端离线，无法启动游戏'
                : running
                  ? 'Minecraft 正在运行中'
                  : '使用已安装的 Minecraft 1.8.9 Forge 实例与当前账号启动游戏'
            }
          >
            <span className="launch-button__label">
              {launching ? (
                <LoaderCircle size={18} className="spin" aria-hidden="true" />
              ) : (
                <Play size={18} fill="currentColor" aria-hidden="true" />
              )}
              <span>{running ? '游戏运行中' : launching ? '正在启动…' : '启动游戏'}</span>
            </span>
            <span className="launch-button__meta">
              {running
                ? `${game?.instanceName ?? 'Minecraft'} · 进程 ${game?.pid ?? '—'} 正在运行`
                : error
                  ? '启动器后端离线 · 请先通过桌面应用打开'
                  : launching
                    ? '正在检查账号、实例与 Java 8…'
                    : `Minecraft ${targetMinecraft} · Forge ${targetForge}`}
            </span>
          </button>
        </section>

        {(launchError || (game?.state === 'failed' && game.message)) && (
          <div className="alert" role="alert">
            <WifiOff className="alert__icon" size={16} aria-hidden="true" />
            <div className="alert__copy">
              <strong>无法启动游戏</strong>
              <p>{launchError ?? game?.message}</p>
            </div>
            {game?.instanceId && (
              <button type="button" className="btn btn--small" onClick={() => navigate('versions')}>
                前往 Versions
              </button>
            )}
          </div>
        )}
        {game?.state === 'exited' && !launchError && (
          <p className="launch-exit-note" role="status">{game.message}{game.logPath ? ` · 日志：${game.logPath}` : ''}</p>
        )}

        <section className="launchpad__steps" aria-labelledby="next-steps-title">
          <div className="section-heading">
            <h2 id="next-steps-title">开始使用</h2>
            <span className="section-heading__meta">后续阶段接入</span>
          </div>
          <div className="step-grid">
            <button type="button" className="step-card" onClick={() => navigate('accounts')}>
              <span className="step-card__icon" aria-hidden="true">
                <CircleUserRound size={20} strokeWidth={1.7} />
              </span>
              <span className="step-card__copy">
                <span className="step-card__status">OFFICIAL OAUTH · WINDOWS 凭据存储</span>
                <strong className="step-card__title">登录 Microsoft 账号</strong>
                <span className="step-card__meta">正版认证与多账号管理</span>
              </span>
              <ArrowUpRight className="step-card__arrow" size={16} aria-hidden="true" />
            </button>

            <button
              type="button"
              className="step-card step-card--violet"
              onClick={() => navigate('versions')}
            >
              <span className="step-card__icon" aria-hidden="true">
                <Boxes size={20} strokeWidth={1.7} />
              </span>
              <span className="step-card__copy">
                <span className="step-card__status">VERSIONS · 版本、安装与实例</span>
                <strong className="step-card__title">安装与管理游戏</strong>
                <span className="step-card__meta">
                  Minecraft {targetMinecraft} · Forge {targetForge}
                </span>
              </span>
              <ArrowUpRight className="step-card__arrow" size={16} aria-hidden="true" />
            </button>
          </div>
        </section>
      </div>

      <aside className="status-panel" aria-label="启动器状态">
        <div className="status-panel__header">
          <h2 className="status-panel__title">运行状态</h2>
          <button
            type="button"
            className="icon-button"
            onClick={onRefresh}
            disabled={refreshing}
            aria-label="重新检测后端"
            title="重新检测后端"
          >
            <RefreshCw size={15} className={refreshing ? 'spin' : undefined} aria-hidden="true" />
          </button>
        </div>

        {online ? (
          <div className="ipc-card" data-testid="ipc-result">
            <span className="ipc-card__dot" aria-hidden="true" />
            <div className="ipc-card__copy">
              <strong>{ping?.message}</strong>
              <span>IPC 往返 {roundTripMs ?? '—'} ms</span>
            </div>
          </div>
        ) : (
          <div className={loading ? 'ipc-card ipc-card--pending' : 'ipc-card ipc-card--offline'}>
            <span
              className={loading ? 'ipc-card__dot ipc-card__dot--pending' : 'ipc-card__dot ipc-card__dot--error'}
              aria-hidden="true"
            />
            <div className="ipc-card__copy">
              <strong>{loading ? '正在连接后端' : 'Rust 后端离线'}</strong>
              <span>{loading ? '等待真实 IPC 响应' : '可点击右上角刷新重试'}</span>
            </div>
          </div>
        )}

        <dl className="status-list">
          <div className="status-row">
            <dt>启动器</dt>
            <dd>{appInfo ? `Spyglass Launcher v${appInfo.version}` : loading ? '正在读取…' : '不可用'}</dd>
          </div>
          <div className="status-row">
            <dt>运行环境</dt>
            <dd>
              {appInfo
                ? `Tauri v${appInfo.tauriVersion} · ${appInfo.platform} · ${appInfo.architecture}`
                : '—'}
            </dd>
          </div>
          <div className="status-row">
            <dt>内核响应</dt>
            <dd className={ping ? 'mono' : undefined}>{ping ? ping.runtime : '—'}</dd>
          </div>
        </dl>

        <div className="target-box">
          <span className="target-box__label">游戏目标</span>
          <div className="target-tags">
            <span className="target-tag">MC {targetMinecraft}</span>
            <span className="target-tag">Forge {targetForge}</span>
            <span className="target-tag">{targetJava}</span>
          </div>
        </div>

        <p className="status-panel__foot">
          <LockKeyhole size={12} aria-hidden="true" />
          <span>登录 Microsoft 账号后，可使用已安装的 Minecraft 1.8.9 Forge 实例启动游戏。</span>
        </p>

        <div className="status-panel__watermark" aria-hidden="true">
          <BrandMark size={184} />
        </div>
      </aside>
    </div>
  );
}
