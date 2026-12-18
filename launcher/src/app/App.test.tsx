import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { invoke } from '@tauri-apps/api/core';
import App from './App';
import type { AppInfo, PingResponse } from '../types/backend';
import type { AuthStatus } from '../types/auth';

vi.mock('@tauri-apps/api/core', () => ({
  invoke: vi.fn(),
}));

vi.mock('@tauri-apps/api/event', () => ({
  listen: vi.fn(async () => () => {}),
}));

const mockedInvoke = vi.mocked(invoke);

const APP_INFO: AppInfo = {
  name: 'Spyglass Launcher',
  version: '0.1.0',
  tauriVersion: '2.13.1',
  targetMinecraft: '1.8.9',
  targetForge: '11.15.1.2318',
  targetJava: 'Java 8 (JDK)',
  platform: 'Windows',
  architecture: 'x64',
  buildProfile: 'development',
  foundationPhase: 'Phase 1 — Foundation',
};

const PING: PingResponse = {
  message: 'pong',
  protocolVersion: '1',
  serverTimeMs: 1_700_000_000_000,
  runtime: 'Rust · Spyglass Launcher 0.1.0 (Tauri 2.13.1)',
};

const AUTH_UNCONFIGURED: AuthStatus = {
  configured: false,
  pending: false,
  accounts: [],
  activeAccountId: null,
  setupHint: '请配置 Microsoft Entra 应用 ID 后重启启动器。',
  redirectUri: null,
};

function mockHealthyBackend() {
  mockedInvoke.mockImplementation(async (command: unknown) => {
    if (command === 'get_app_info') return APP_INFO;
    if (command === 'ping_backend') return PING;
    if (command === 'auth_status') return AUTH_UNCONFIGURED;
    if (command === 'settings_get') {
      return {
        settings: {
          manifestVersion: 1,
          windowWidth: 854,
          windowHeight: 480,
          javaPath: null,
          minMemoryMb: 256,
          maxMemoryMb: 1024,
          jvmArguments: [],
          gameDirectory: null,
          cacheDirectory: null,
        },
        defaultGameDirectory: 'C:\\Users\\Test\\AppData\\Roaming\\com.spyglass.launcher\\minecraft',
        defaultCacheDirectory: 'C:\\Users\\Test\\AppData\\Roaming\\com.spyglass.launcher\\cache',
        warning: null,
      };
    }
    if (command === 'java_detect') return { runtimes: [], selectedPath: null, warning: null };
    if (command === 'instances_list') return [];
    if (command === 'installs_list') return [];
    if (command === 'downloads_list') return [];
    if (command === 'logs_list') return [];
    if (command === 'updates_check') {
      return {
        currentVersion: '0.1.0',
        latestVersion: '0.1.0',
        updateAvailable: false,
        isPrerelease: true,
        tagName: 'v0.1.0',
        releaseName: 'Spyglass Client v0.1.0',
        publishedAt: '2026-12-18T12:31:13Z',
        releaseNotes: '',
        releaseUrl: 'https://github.com/fguyfguiyytu/Spyglass-Client/releases/tag/v0.1.0',
        asset: null,
      };
    }
    if (command === 'game_status') {
      return {
        state: 'idle', instanceId: null, instanceName: null, pid: null, startedAt: null,
        finishedAt: null, exitCode: null, logPath: null, message: '游戏尚未启动',
      };
    }
    if (command === 'versions_catalog') {
      return {
        latestRelease: '1.21.4',
        latestSnapshot: '25w02a',
        minecraftVersions: [{ id: '1.8.9', versionType: 'release', releaseTime: '2015-12-09T09:15:00+00:00' }],
        forgeVersions: [{ minecraftVersion: '1.8.9', forgeVersion: '11.15.1.2318', fullVersion: '1.8.9-11.15.1.2318' }],
        targetMinecraft: '1.8.9',
        targetForge: '11.15.1.2318',
        fetchedAtMs: 1,
        warnings: [],
      };
    }
    throw new Error(`Unexpected command: ${String(command)}`);
  });
}

describe('Spyglass Launcher App', () => {
  beforeEach(() => {
    mockedInvoke.mockReset();
    window.location.hash = '#/home';
  });

  it('shows real metadata and handshake response returned by Rust', async () => {
    mockHealthyBackend();
    render(<App />);

    expect(await screen.findByText('Spyglass Launcher v0.1.0')).toBeInTheDocument();
    expect(screen.getByText(/Tauri v2\.13\.1/)).toHaveTextContent('Windows · x64');
    expect(screen.getAllByText(/1\.8\.9/).length).toBeGreaterThan(0);
    expect(screen.getAllByText(/11\.15\.1\.2318/).length).toBeGreaterThan(0);
    expect(await screen.findByText('pong')).toBeInTheDocument();
    expect(screen.getByText(PING.runtime)).toBeInTheDocument();
    expect(screen.getByTestId('ipc-result')).toBeInTheDocument();
    expect(screen.getAllByText('ONLINE').length).toBeGreaterThan(0);
    expect(mockedInvoke).toHaveBeenCalledWith('get_app_info');
    expect(mockedInvoke).toHaveBeenCalledWith('ping_backend');
  });

  it('re-invokes both backend commands when the user requests a new handshake', async () => {
    mockHealthyBackend();
    render(<App />);
    await screen.findByText('pong');

    fireEvent.click(screen.getByRole('button', { name: '重新检测后端' }));

    await waitFor(() => {
      expect(mockedInvoke).toHaveBeenCalledTimes(4);
    });
    expect(mockedInvoke.mock.calls.filter(([name]) => name === 'get_app_info')).toHaveLength(2);
    expect(mockedInvoke.mock.calls.filter(([name]) => name === 'ping_backend')).toHaveLength(2);
  });

  it('shows an honest error state when the Tauri backend is unavailable', async () => {
    mockedInvoke.mockRejectedValue(new Error('IPC bridge unavailable'));
    render(<App />);

    expect(await screen.findByRole('alert')).toHaveTextContent('Rust 后端尚未连接');
    expect(screen.getByRole('alert')).toHaveTextContent('IPC bridge unavailable');
    expect(screen.getAllByText('OFFLINE').length).toBeGreaterThan(0);
    expect(screen.queryByTestId('ipc-result')).not.toBeInTheDocument();
    const launchButton = screen.getByRole('button', { name: /启动游戏/i });
    expect(launchButton).toBeDisabled();
    expect(launchButton).toHaveTextContent('启动器后端离线');
  });

  it('shows the real backend error when Play cannot launch without an account or installed instance', async () => {
    mockHealthyBackend();
    const base = mockedInvoke.getMockImplementation() as ((command: string, ...args: unknown[]) => Promise<unknown>) | undefined;
    mockedInvoke.mockImplementation(async (command: unknown, ...args: unknown[]) => {
      if (command === 'launch_game') {
        throw new Error('还没有已保存的 Microsoft 账号，请先在 Accounts 中登录');
      }
      return base!(String(command), ...args);
    });
    render(<App />);
    await screen.findByText('pong');
    const launchButton = screen.getByRole('button', { name: /启动游戏/i });
    expect(launchButton).not.toBeDisabled();
    fireEvent.click(launchButton);
    expect(await screen.findByRole('alert')).toHaveTextContent('还没有已保存的 Microsoft 账号');
    expect(mockedInvoke).toHaveBeenCalledWith('launch_game', {});
  });

  it('navigates between real Accounts, Downloads, Logs and About pages through the icon rail', async () => {
    mockHealthyBackend();
    render(<App />);
    await screen.findByText('pong');

    fireEvent.click(screen.getByRole('button', { name: 'Accounts' }));
    expect(await screen.findByRole('heading', { level: 2, name: '你的账号' })).toBeInTheDocument();
    expect(await screen.findByText('Microsoft OAuth 尚未配置')).toBeInTheDocument();
    expect(screen.queryByText('SCHEDULED · PHASE 4')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: /添加 Microsoft 账号/ })).toBeDisabled();

    fireEvent.click(screen.getByRole('button', { name: 'Downloads' }));
    expect(await screen.findByRole('heading', { level: 2, name: '下载与安装' })).toBeInTheDocument();
    expect(await screen.findByText('还没有安装任务')).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 1, name: 'Downloads' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Logs' }));
    expect(await screen.findByRole('heading', { level: 2, name: '日志与崩溃报告' })).toBeInTheDocument();
    expect(await screen.findByText('还没有日志文件')).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 1, name: 'Logs' })).toBeInTheDocument();
    expect(mockedInvoke).toHaveBeenCalledWith('logs_list');

    fireEvent.click(screen.getByRole('button', { name: 'About' }));
    expect(await screen.findByRole('heading', { level: 2, name: '关于 Spyglass' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 3, name: 'Spyglass Launcher' })).toBeInTheDocument();
    expect(screen.getByText('启动器版本').parentElement).toHaveTextContent('v0.1.0');
    expect(screen.getByText('Development（开发构建）')).toBeInTheDocument();
    expect(screen.queryByText(/SCHEDULED/)).not.toBeInTheDocument();
    await waitFor(() => expect(screen.getByTestId('update-status')).toHaveTextContent('已是最新版本 v0.1.0'));
    expect(mockedInvoke).toHaveBeenCalledWith('updates_check');

    fireEvent.click(screen.getByRole('button', { name: 'Home' }));
    expect(await screen.findByText('pong')).toBeInTheDocument();
    expect(window.location.hash).toBe('#/home');
  });

  it('opens the real Versions page from the icon rail', async () => {
    mockHealthyBackend();
    render(<App />);
    await screen.findByText('pong');

    fireEvent.click(screen.getByRole('button', { name: 'Versions' }));
    expect(await screen.findByRole('heading', { level: 2, name: '游戏实例' })).toBeInTheDocument();
    expect(await screen.findByRole('option', { name: /1\.8\.9-11\.15\.1\.2318/ })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /创建实例/ })).toBeDisabled();
  });

  it('opens the real Settings page from the icon rail', async () => {
    mockHealthyBackend();
    render(<App />);
    await screen.findByText('pong');

    fireEvent.click(screen.getByRole('button', { name: 'Settings' }));
    expect(await screen.findByRole('heading', { level: 2, name: '启动器设置' })).toBeInTheDocument();
    expect(await screen.findByLabelText(/游戏窗口宽度/)).toHaveValue(854);
    expect(screen.getByRole('button', { name: 'Java' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Memory' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'JVM Arguments' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Storage' })).toBeInTheDocument();
  });

  it('links the launchpad account card to real Accounts and install card to real Versions', async () => {
    mockHealthyBackend();
    render(<App />);
    await screen.findByText('pong');

    fireEvent.click(screen.getByRole('button', { name: /登录 Microsoft 账号/ }));
    expect(await screen.findByRole('heading', { level: 2, name: '你的账号' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Home' }));
    fireEvent.click(await screen.findByRole('button', { name: /安装与管理游戏/ }));
    expect(await screen.findByRole('heading', { level: 2, name: '游戏实例' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 1, name: 'Versions' })).toBeInTheDocument();
  });
});
