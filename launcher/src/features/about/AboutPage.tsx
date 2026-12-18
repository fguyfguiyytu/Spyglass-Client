import { useState, type MouseEvent } from 'react';
import {
  AlertTriangle,
  BookOpen,
  Code2,
  ExternalLink,
  Gamepad2,
  LoaderCircle,
  MessageSquareWarning,
  RefreshCw,
  Scale,
} from 'lucide-react';
import { BrandMark } from '../../components/BrandMark';
import { describeError, openProjectLink, type ProjectLinkId } from '../../services/backend';
import type { AppInfo } from '../../types/backend';
import { UpdatePanel } from './UpdatePanel';

export const PROJECT_LINKS = {
  repository: 'https://github.com/fguyfguiyytu/Spyglass-Client',
  issues: 'https://github.com/fguyfguiyytu/Spyglass-Client/issues',
  appIdReview: 'https://github.com/fguyfguiyytu/Spyglass-Client/blob/main/docs/APPID-REVIEW.md',
} as const;

const PROJECT_LINK_RESOURCES: Record<keyof typeof PROJECT_LINKS, ProjectLinkId> = {
  repository: 'repository',
  issues: 'issues',
  appIdReview: 'appid_review',
};

export function describeBuildProfile(profile: string): string {
  switch (profile) {
    case 'release':
      return 'Release（发布构建）';
    case 'development':
      return 'Development（开发构建）';
    default:
      return profile;
  }
}

interface AboutPageProps {
  appInfo: AppInfo | null;
  loading?: boolean;
  error?: string | null;
  onRefresh?: () => void | Promise<void>;
}

export function AboutPage({ appInfo, loading = false, error = null, onRefresh }: AboutPageProps) {
  const [linkNotice, setLinkNotice] = useState<string | null>(null);
  const [linkError, setLinkError] = useState<string | null>(null);

  const handleOpenLink = async (event: MouseEvent<HTMLAnchorElement>, resource: ProjectLinkId) => {
    event.preventDefault();
    setLinkNotice(null);
    setLinkError(null);
    try {
      await openProjectLink(resource);
      setLinkNotice('已请求系统默认浏览器打开项目链接。');
    } catch (openError) {
      setLinkError(describeError(openError));
    }
  };

  return (
    <div className="about-page">
      <div className="versions-page__header">
        <div>
          <h2>关于 Spyglass</h2>
          <p>了解启动器的品牌、当前运行版本、开源许可与项目入口。</p>
        </div>
      </div>

      {linkError && (
        <div className="alert accounts-alert" role="alert">
          <AlertTriangle size={16} className="alert__icon" aria-hidden="true" />
          <div className="alert__copy">
            <strong>无法打开项目链接</strong>
            <p>{linkError}</p>
          </div>
        </div>
      )}
      {linkNotice && <p className="logs-notice" role="status">{linkNotice}</p>}

      {!appInfo ? (
        loading ? (
          <div className="logs-panel about-unavailable" role="status">
            <LoaderCircle size={20} className="spin" aria-hidden="true" />
            <strong>正在读取启动器元数据…</strong>
          </div>
        ) : (
          <div className="logs-panel about-unavailable">
            <div className="alert accounts-alert about-unavailable__alert" role="alert">
              <AlertTriangle size={16} className="alert__icon" aria-hidden="true" />
              <div className="alert__copy">
                <strong>无法读取启动器元数据</strong>
                <p>{error ?? 'Rust 后端尚未返回运行信息，此处不会展示猜测的版本号。'}</p>
              </div>
            </div>
            {onRefresh && (
              <button type="button" className="btn btn--small" onClick={() => void onRefresh()}>
                <RefreshCw size={13} aria-hidden="true" />
                重新检测后端
              </button>
            )}
          </div>
        )
      ) : (
        <>
          <section className="about-hero" aria-label="品牌">
            <BrandMark size={78} showOrbit />
            <div className="about-hero__copy">
              <span className="about-eyebrow">SPYGLASS CLIENT</span>
              <h3>{appInfo.name}</h3>
              <p>为 Minecraft Java Edition 1.8.9 与 Forge 打造的桌面启动器，专注于可靠安装、真实校验与清晰的启动状态。</p>
              <div className="about-tags" aria-label="技术栈">
                <span>Rust</span>
                <span>Tauri 2</span>
                <span>React 19</span>
                <span>TypeScript</span>
                <span>Vite</span>
              </div>
            </div>
          </section>

          <UpdatePanel currentVersion={appInfo.version} />

          <div className="about-grid">
            <section className="about-panel" aria-label="运行信息">
              <div className="versions-section-head">
                <h3>运行信息</h3>
                <span>来自当前运行的后端元数据</span>
              </div>
              <dl className="about-specs">
                <div>
                  <dt>启动器版本</dt>
                  <dd>v{appInfo.version}</dd>
                </div>
                <div>
                  <dt>Tauri</dt>
                  <dd>v{appInfo.tauriVersion}</dd>
                </div>
                <div>
                  <dt>目标 Minecraft</dt>
                  <dd>{appInfo.targetMinecraft}</dd>
                </div>
                <div>
                  <dt>目标 Forge</dt>
                  <dd>{appInfo.targetForge}</dd>
                </div>
                <div>
                  <dt>目标 Java</dt>
                  <dd>{appInfo.targetJava}</dd>
                </div>
                <div>
                  <dt>运行平台</dt>
                  <dd>{appInfo.platform} · {appInfo.architecture}</dd>
                </div>
                <div>
                  <dt>构建配置</dt>
                  <dd>{describeBuildProfile(appInfo.buildProfile)}</dd>
                </div>
                <div>
                  <dt>基础阶段</dt>
                  <dd>{appInfo.foundationPhase}</dd>
                </div>
              </dl>
              <p className="about-hint">版本、平台与目标环境读取自编译进二进制的真实元数据；这里不会虚构发布版本或签名状态。</p>
            </section>

            <div className="about-side">
              <section className="about-panel" aria-label="项目与作者">
                <div className="versions-section-head">
                  <h3>项目与作者</h3>
                  <Code2 size={15} aria-hidden="true" />
                </div>
                <p className="about-author">作者与维护：<strong>Spyglass Client</strong></p>
                <p className="about-copy">启动器与客户端 Mod 由 Spyglass Client 项目维护，源代码与开发进展公开在 GitHub。</p>
                <div className="about-links">
                  <a
                    className="about-link"
                    href={PROJECT_LINKS.repository}
                    target="_blank"
                    rel="noopener noreferrer"
                    onClick={(event) => void handleOpenLink(event, PROJECT_LINK_RESOURCES.repository)}
                  >
                    <Code2 size={14} aria-hidden="true" />
                    <span>GitHub 仓库</span>
                    <ExternalLink size={12} aria-hidden="true" />
                  </a>
                  <a
                    className="about-link"
                    href={PROJECT_LINKS.issues}
                    target="_blank"
                    rel="noopener noreferrer"
                    onClick={(event) => void handleOpenLink(event, PROJECT_LINK_RESOURCES.issues)}
                  >
                    <MessageSquareWarning size={14} aria-hidden="true" />
                    <span>问题反馈</span>
                    <ExternalLink size={12} aria-hidden="true" />
                  </a>
                  <a
                    className="about-link"
                    href={PROJECT_LINKS.appIdReview}
                    target="_blank"
                    rel="noopener noreferrer"
                    onClick={(event) => void handleOpenLink(event, PROJECT_LINK_RESOURCES.appIdReview)}
                  >
                    <BookOpen size={14} aria-hidden="true" />
                    <span>Minecraft AppID 审批说明</span>
                    <ExternalLink size={12} aria-hidden="true" />
                  </a>
                </div>
                <code className="about-url">github.com/fguyfguiyytu/Spyglass-Client</code>
              </section>

              <section className="about-panel" aria-label="许可证与声明">
                <div className="versions-section-head">
                  <h3>许可证与声明</h3>
                  <Scale size={15} aria-hidden="true" />
                </div>
                <ul className="about-licenses">
                  <li><strong>启动器代码</strong><span>MIT License（见 Cargo.toml 与仓库 LICENSE）</span></li>
                  <li><strong>界面字体</strong><span>Inter、Rajdhani · SIL Open Font License 1.1，许可证文本随应用资源提供。</span></li>
                  <li><strong>Minecraft</strong><span>Minecraft 是 Mojang Studios 的商标。Spyglass Client 与 Mojang、Microsoft 无关联，也未获其认可。</span></li>
                </ul>
                <p className="about-disclaimer">
                  <Gamepad2 size={13} aria-hidden="true" />
                  <span>启动器不捆绑 Minecraft 游戏文件；安装时仅从 Mojang / Forge 官方来源下载并校验。</span>
                </p>
              </section>
            </div>
          </div>
        </>
      )}
    </div>
  );
}
