import { useState } from 'react';
import {
  AlertTriangle,
  Check,
  CircleUserRound,
  Copy,
  LoaderCircle,
  LogOut,
  RefreshCw,
  ShieldCheck,
  Trash2,
  UserPlus,
} from 'lucide-react';
import type { AccountSummary } from '../../types/auth';
import { useAccounts } from './useAccounts';

const AVATAR_TONES = ['#27d9f2', '#895bff', '#24d18b', '#f0b66a', '#f07c95'];

function avatarTone(id: string): string {
  let hash = 0;
  for (let index = 0; index < id.length; index++) {
    hash = (hash * 31 + id.charCodeAt(index)) % 9973;
  }
  return AVATAR_TONES[hash % AVATAR_TONES.length];
}

function initialOf(name: string): string {
  const trimmed = name.trim();
  return trimmed ? trimmed.charAt(0).toUpperCase() : '?';
}

function errorMessage(error: unknown): string {
  return error instanceof Error ? error.message : '无法复制到剪贴板，请手动选择链接复制。';
}

export function AccountsPage() {
  const accounts = useAccounts();
  const [copied, setCopied] = useState(false);
  const [confirmRemove, setConfirmRemove] = useState<string | null>(null);
  const { status, loading, busy, error, notice, login } = accounts;

  const copyLoginUrl = async () => {
    if (!login) {
      return;
    }
    try {
      await navigator.clipboard.writeText(login.authUrl);
      setCopied(true);
    } catch (copyError) {
      setCopied(false);
      window.prompt(errorMessage(copyError), login.authUrl);
    }
  };

  const renderAccount = (account: AccountSummary) => {
    const verifying = busy === `verify:${account.id}`;
    const switching = busy === `switch:${account.id}`;
    const removing = busy === `remove:${account.id}`;
    const cardBusy = verifying || switching || removing;
    const confirming = confirmRemove === account.id;
    return (
      <article
        key={account.id}
        className={account.active ? 'account-card account-card--active' : 'account-card'}
      >
        <div className="account-card__main">
          <span
            className="account-avatar"
            style={{ backgroundColor: `${avatarTone(account.id)}1f`, color: avatarTone(account.id) }}
            aria-hidden="true"
          >
            {initialOf(account.name)}
          </span>
          <div className="account-card__copy">
            <div className="account-card__title-row">
              <strong>{account.name}</strong>
              {account.active && (
                <span className="account-badge account-badge--active">
                  <Check size={11} aria-hidden="true" />
                  当前账号
                </span>
              )}
              {account.needsReauth && (
                <span className="account-badge account-badge--warning">
                  <AlertTriangle size={11} aria-hidden="true" />
                  需要重新登录
                </span>
              )}
            </div>
            <span className="account-card__meta">Microsoft 账号 · Minecraft Java Edition</span>
            <span className="account-card__id">档案 ID {account.id}</span>
          </div>
        </div>
        <div className="account-card__actions">
          <button
            type="button"
            className="btn btn--small"
            onClick={() => void accounts.verify(account.id)}
            disabled={Boolean(busy)}
            title="通过 Microsoft 刷新链路重新检查该账号会话"
          >
            <ShieldCheck size={14} aria-hidden="true" />
            {verifying ? '正在验证…' : '验证会话'}
          </button>
          <button
            type="button"
            className="btn btn--small"
            onClick={() => void accounts.switchTo(account.id)}
            disabled={Boolean(busy) || account.active}
            title={account.active ? '该账号已是当前账号' : '切换为当前启动账号'}
          >
            <RefreshCw size={14} aria-hidden="true" />
            {switching ? '正在切换…' : '切换'}
          </button>
          {confirming ? (
            <button
              type="button"
              className="btn btn--small btn--danger"
              onClick={() => {
                setConfirmRemove(null);
                void accounts.remove(account.id);
              }}
              disabled={Boolean(busy)}
            >
              <Trash2 size={14} aria-hidden="true" />
              {removing ? '正在移除…' : '确认移除'}
            </button>
          ) : (
            <button
              type="button"
              className="btn btn--small"
              onClick={() => setConfirmRemove(account.id)}
              disabled={Boolean(busy) || cardBusy}
              title="删除本地账号与 Windows 凭据"
            >
              <LogOut size={14} aria-hidden="true" />
              移除
            </button>
          )}
          {confirming && (
            <button
              type="button"
              className="btn btn--small btn--ghost"
              onClick={() => setConfirmRemove(null)}
              disabled={Boolean(busy)}
            >
              取消
            </button>
          )}
        </div>
      </article>
    );
  };

  return (
    <div className="accounts-page">
      <div className="accounts-page__main">
        <div className="accounts-page__header">
          <div>
            <h2>你的账号</h2>
            <p>使用 Microsoft 官方授权登录 Minecraft Java Edition 正版账号。</p>
          </div>
          <button
            type="button"
            className="btn btn--small"
            onClick={() => void accounts.refresh()}
            disabled={loading || Boolean(busy) || Boolean(login)}
            title="重新读取账号状态"
          >
            <RefreshCw size={14} className={loading ? 'spin' : undefined} aria-hidden="true" />
            刷新状态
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
              <strong>账号操作失败</strong>
              <p>{error}</p>
            </div>
          </div>
        )}

        {loading && !status && (
          <div className="accounts-empty">
            <LoaderCircle size={18} className="spin" aria-hidden="true" />
            <span>正在读取本机账号状态…</span>
          </div>
        )}

        {!loading && status && !status.configured && (
          <section className="accounts-setup">
            <div className="accounts-setup__icon" aria-hidden="true">
              <CircleUserRound size={22} strokeWidth={1.7} />
            </div>
            <div>
              <strong>Microsoft OAuth 尚未配置</strong>
              <p>{status.setupHint ?? '需要配置 Microsoft Entra 公共客户端应用后才能登录。'}</p>
            </div>
          </section>
        )}

        {status?.accounts.length === 0 && status.configured && !login && (
          <div className="accounts-empty">
            <CircleUserRound size={22} strokeWidth={1.6} aria-hidden="true" />
            <strong>还没有 Microsoft 账号</strong>
            <span>点击“添加 Microsoft 账号”开始官方授权登录。</span>
          </div>
        )}

        {status && status.accounts.length > 0 && (
          <section className="account-list" aria-label="已保存的账号">
            {status.accounts.map(renderAccount)}
          </section>
        )}

        {login && (
          <section className="accounts-login" aria-label="Microsoft 登录进行中">
            <div className="accounts-login__head">
              <LoaderCircle size={16} className="spin" aria-hidden="true" />
              <strong>等待 Microsoft 官方登录完成…</strong>
            </div>
            <p>
              请在浏览器中完成 Microsoft 账号登录与 Minecraft 授权。启动器不会接收或保存你的 Microsoft 密码。
            </p>
            <div className="accounts-login__link">
              <input
                readOnly
                aria-label="Microsoft 官方登录链接"
                value={login.authUrl}
                onFocus={(event) => event.currentTarget.select()}
              />
              <button type="button" className="btn btn--small" onClick={() => void copyLoginUrl()}>
                <Copy size={13} aria-hidden="true" />
                {copied ? '已复制' : '复制链接'}
              </button>
            </div>
            <span className="accounts-login__hint">
              登录流程将在 {Math.round(login.expiresInSeconds / 60)} 分钟内有效；回调地址：{login.redirectUri}。若当前没有自动打开浏览器，请手动打开上方链接。
              如浏览器提示重定向 URI 无效，请在 Microsoft Entra 应用“Authentication”中添加该精确地址（平台选“移动和桌面应用程序”）并启用“允许公共客户端流”。
            </span>
            <button
              type="button"
              className="btn btn--small btn--ghost"
              onClick={() => void accounts.cancelLogin()}
              disabled={busy === 'cancel'}
            >
              取消登录
            </button>
          </section>
        )}
      </div>

      <aside className="accounts-side" aria-label="账号操作">
        <div className="accounts-side__card">
          <span className="accounts-side__eyebrow">MICROSOFT ACCOUNT</span>
          <h3>添加正版账号</h3>
          <p>
            使用官方 OAuth 2.0 授权码 + PKCE 登录；随后验证 Xbox Live、XSTS 与 Minecraft Java Edition 所有权。
          </p>
          <button
            type="button"
            className="accounts-add-button"
            onClick={() => void accounts.startLogin()}
            disabled={!status?.configured || Boolean(busy) || Boolean(login)}
          >
            {busy === 'login' ? (
              <LoaderCircle size={16} className="spin" aria-hidden="true" />
            ) : (
              <UserPlus size={16} aria-hidden="true" />
            )}
            {busy === 'login' ? '正在创建登录会话…' : '添加 Microsoft 账号'}
          </button>
          {status && !status.configured && (
            <span className="accounts-side__hint">配置客户端应用 ID 后此按钮才可用。</span>
          )}
          {status?.configured && status.redirectUri && (
            <div className="accounts-side__redirect" role="note">
              <strong>重定向 URI</strong>
              <code>{status.redirectUri}</code>
              <span>
                请确保 Microsoft Entra 应用“身份验证”页面中已注册完全一致的 URI（平台选“移动和桌面应用程序”），并在“高级设置”中启用“允许公共客户端流”。
              </span>
            </div>
          )}
        </div>
        <ul className="accounts-side__notes">
          <li>令牌只保存在 Windows 凭据管理器中，不会写入普通 JSON 配置。</li>
          <li>启动器不会在界面或日志中显示 Access Token / Refresh Token。</li>
          <li>登录成功只是第一步，所有权验证失败时不会显示为可用账号。</li>
        </ul>
      </aside>
    </div>
  );
}
