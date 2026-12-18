import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { invoke } from '@tauri-apps/api/core';
import { AboutPage, PROJECT_LINKS, describeBuildProfile } from './AboutPage';
import type { AppInfo } from '../../types/backend';
import type { UpdateCheckResult } from '../../types/updater';

vi.mock('@tauri-apps/api/core', () => ({ invoke: vi.fn() }));

const mockedInvoke = vi.mocked(invoke);

const UP_TO_DATE: UpdateCheckResult = {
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

const APP_INFO: AppInfo = {
  name: 'Spyglass Launcher',
  version: '0.1.0',
  tauriVersion: '2.13.1',
  targetMinecraft: '1.8.9',
  targetForge: '11.15.1.2318',
  targetJava: 'Java 8 (JDK)',
  platform: 'Windows',
  architecture: 'x64',
  buildProfile: 'release',
  foundationPhase: 'Phase 1 — Foundation',
};

describe('AboutPage real metadata, links and licenses', () => {
  beforeEach(() => {
    mockedInvoke.mockReset();
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'updates_check') return UP_TO_DATE;
      throw new Error(`Unexpected command: ${String(command)}`);
    });
  });

  it('renders backend metadata, author, project links and license notices', async () => {
    render(<AboutPage appInfo={APP_INFO} />);

    await waitFor(() => expect(screen.getByTestId('update-status')).toHaveTextContent('已是最新版本 v0.1.0'));
    expect(screen.getByRole('heading', { level: 3, name: '启动器更新' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 2, name: '关于 Spyglass' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 3, name: 'Spyglass Launcher' })).toBeInTheDocument();
    const runtime = screen.getByRole('region', { name: '运行信息' });
    expect(within(runtime).getByText('v0.1.0')).toBeInTheDocument();
    expect(within(runtime).getByText('v2.13.1')).toBeInTheDocument();
    expect(within(runtime).getByText('1.8.9')).toBeInTheDocument();
    expect(within(runtime).getByText('11.15.1.2318')).toBeInTheDocument();
    expect(within(runtime).getByText('Java 8 (JDK)')).toBeInTheDocument();
    expect(within(runtime).getByText('Windows · x64')).toBeInTheDocument();
    expect(within(runtime).getByText('Release（发布构建）')).toBeInTheDocument();
    expect(within(runtime).getByText('Phase 1 — Foundation')).toBeInTheDocument();
    expect(screen.getByText(/作者与维护/)).toHaveTextContent('Spyglass Client');
    expect(screen.getByText(/MIT License/)).toBeInTheDocument();
    expect(screen.getByText(/SIL Open Font License 1\.1/)).toBeInTheDocument();
    expect(screen.getByText(/Minecraft 是 Mojang Studios 的商标/)).toBeInTheDocument();
    expect(screen.getByText(/启动器不捆绑 Minecraft 游戏文件/)).toBeInTheDocument();

    const repository = screen.getByRole('link', { name: /GitHub 仓库/ });
    expect(repository).toHaveAttribute('href', PROJECT_LINKS.repository);
    expect(repository).toHaveAttribute('target', '_blank');
    expect(repository).toHaveAttribute('rel', 'noopener noreferrer');
    expect(screen.getByRole('link', { name: /问题反馈/ })).toHaveAttribute('href', PROJECT_LINKS.issues);
    expect(screen.getByRole('link', { name: /Minecraft AppID 审批说明/ })).toHaveAttribute('href', PROJECT_LINKS.appIdReview);
    expect(screen.getByText('github.com/fguyfguiyytu/Spyglass-Client')).toBeInTheDocument();
  });

  it('opens allowlisted project links through the backend command and reports real failures', async () => {
    mockedInvoke.mockImplementation(async (command: unknown, args?: unknown) => {
      if (command === 'updates_check') return UP_TO_DATE;
      if (command === 'open_project_link') {
        const resource = (args as { resource?: string } | undefined)?.resource;
        if (resource === 'repository') return undefined;
        if (resource === 'issues') throw new Error('无法调用系统默认浏览器打开项目链接');
      }
      throw new Error(`Unexpected command: ${String(command)}`);
    });
    render(<AboutPage appInfo={APP_INFO} />);
    await waitFor(() => expect(screen.getByTestId('update-status')).toHaveTextContent('已是最新版本'));

    fireEvent.click(screen.getByRole('link', { name: /GitHub 仓库/ }));
    await waitFor(() => expect(mockedInvoke).toHaveBeenCalledWith('open_project_link', { resource: 'repository' }));
    expect(await screen.findByText('已请求系统默认浏览器打开项目链接。')).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('link', { name: /问题反馈/ }));
    expect(await screen.findByRole('alert')).toHaveTextContent('无法打开项目链接');
    expect(screen.getByRole('alert')).toHaveTextContent('无法调用系统默认浏览器打开项目链接');
    expect(mockedInvoke).toHaveBeenLastCalledWith('open_project_link', { resource: 'issues' });
    expect(screen.queryByText('已请求系统默认浏览器打开项目链接。')).not.toBeInTheDocument();
  });

  it('maps build profiles without inventing release metadata', () => {
    expect(describeBuildProfile('release')).toBe('Release（发布构建）');
    expect(describeBuildProfile('development')).toBe('Development（开发构建）');
    expect(describeBuildProfile('custom')).toBe('custom');
  });

  it('shows loading and backend failure states and can ask for a new handshake', () => {
    const onRefresh = vi.fn();
    const { rerender } = render(<AboutPage appInfo={null} loading onRefresh={onRefresh} />);

    expect(screen.getByRole('status')).toHaveTextContent('正在读取启动器元数据…');
    expect(screen.queryByText('v0.1.0')).not.toBeInTheDocument();
    expect(screen.queryByRole('link')).not.toBeInTheDocument();

    rerender(<AboutPage appInfo={null} loading={false} error="IPC bridge unavailable" onRefresh={onRefresh} />);
    expect(screen.getByRole('alert')).toHaveTextContent('无法读取启动器元数据');
    expect(screen.getByRole('alert')).toHaveTextContent('IPC bridge unavailable');
    expect(screen.queryByText('Spyglass Launcher')).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: '重新检测后端' }));
    expect(onRefresh).toHaveBeenCalledTimes(1);
  });
});
