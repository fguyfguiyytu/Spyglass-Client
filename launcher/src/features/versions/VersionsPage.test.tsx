import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { invoke } from '@tauri-apps/api/core';
import { VersionsPage } from './VersionsPage';
import type { GameInstance, VersionCatalog } from '../../types/versions';

vi.mock('@tauri-apps/api/core', () => ({
  invoke: vi.fn(),
}));

const mockedInvoke = vi.mocked(invoke);

function catalog(): VersionCatalog {
  return {
    latestRelease: '1.21.4',
    latestSnapshot: '25w02a',
    minecraftVersions: [
      { id: '1.21.4', versionType: 'release', releaseTime: '2024-12-03T10:00:00+00:00' },
      { id: '1.8.9', versionType: 'release', releaseTime: '2015-12-09T09:15:00+00:00' },
    ],
    forgeVersions: [
      { minecraftVersion: '1.8.9', forgeVersion: '11.15.1.2319', fullVersion: '1.8.9-11.15.1.2319' },
      { minecraftVersion: '1.8.9', forgeVersion: '11.15.1.2318', fullVersion: '1.8.9-11.15.1.2318' },
    ],
    targetMinecraft: '1.8.9',
    targetForge: '11.15.1.2318',
    fetchedAtMs: 1_700_000_000_000,
    warnings: [],
  };
}

function instance(overrides: Partial<GameInstance> = {}): GameInstance {
  return {
    id: 'my-pvp',
    name: 'My PvP',
    minecraftVersion: '1.8.9',
    loader: 'forge',
    loaderVersion: '11.15.1.2318',
    directory: 'C:\\Users\\Test\\AppData\\Roaming\\com.spyglass.launcher\\instances\\my-pvp',
    createdAt: 1,
    installState: 'not_installed',
    ...overrides,
  };
}

describe('VersionsPage real instance management', () => {
  beforeEach(() => {
    mockedInvoke.mockReset();
  });

  it('shows official catalog data and creates a real managed instance with the selected Forge build', async () => {
    mockedInvoke.mockImplementation(async (command: unknown, payload?: unknown) => {
      if (command === 'versions_catalog') return catalog();
      if (command === 'instances_list') return [];
      if (command === 'instances_create') {
        const request = (payload as { request: { name: string; minecraftVersion: string; forgeVersion: string } }).request;
        expect(request).toEqual({ name: 'My PvP', minecraftVersion: '1.8.9', forgeVersion: '11.15.1.2318' });
        return instance({ name: request.name });
      }
      if (command === 'installs_list') return [];
      throw new Error(`Unexpected command ${String(command)}`);
    });
    render(<VersionsPage />);

    expect(await screen.findByText('1.21.4')).toBeInTheDocument();
    expect(screen.getByText('Forge 1.8.9 构建')).toBeInTheDocument();
    expect(screen.getByRole('option', { name: '1.8.9-11.15.1.2318（项目目标）' })).toBeInTheDocument();
    expect(screen.getByLabelText(/Forge 版本/)).toHaveValue('11.15.1.2318');
    expect(screen.getByText('还没有游戏实例')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /创建实例/ })).toBeDisabled();

    fireEvent.change(screen.getByLabelText(/实例名称/), { target: { value: 'My PvP' } });
    expect(screen.getByRole('button', { name: /创建实例/ })).not.toBeDisabled();
    fireEvent.click(screen.getByRole('button', { name: /创建实例/ }));

    await waitFor(() => {
      expect(mockedInvoke).toHaveBeenCalledWith('instances_create', {
        request: { name: 'My PvP', minecraftVersion: '1.8.9', forgeVersion: '11.15.1.2318' },
      });
    });
    expect(await screen.findByText(/已创建独立实例“My PvP”的目录与元数据；游戏文件尚未安装/)).toBeInTheDocument();
    expect(screen.getByText('My PvP')).toBeInTheDocument();
    expect(screen.getByText(/instances\\my-pvp/)).toBeInTheDocument();
    expect(screen.getByText('游戏文件未安装')).toBeInTheDocument();
    expect(screen.queryByText('游戏文件已安装')).not.toBeInTheDocument();
  });

  it('copies an instance through the backend and displays the real returned copy', async () => {
    mockedInvoke.mockImplementation(async (command: unknown, payload?: unknown) => {
      if (command === 'versions_catalog') return catalog();
      if (command === 'instances_list') return [instance()];
      if (command === 'instances_copy') {
        expect(payload).toEqual({ instanceId: 'my-pvp' });
        return instance({ id: 'my-pvp-copy', name: 'My PvP Copy', directory: 'C:\\instances\\my-pvp-copy' });
      }
      if (command === 'installs_list') return [];
      throw new Error(`Unexpected command ${String(command)}`);
    });
    render(<VersionsPage />);
    await screen.findByText('My PvP');

    fireEvent.click(screen.getByRole('button', { name: /复制实例/ }));
    expect(await screen.findByText('My PvP Copy')).toBeInTheDocument();
    expect(screen.getByText(/已复制为“My PvP Copy”/)).toBeInTheDocument();
    expect(screen.getByText('2 个')).toBeInTheDocument();
  });

  it('requires inline confirmation before deleting an instance directory', async () => {
    mockedInvoke.mockImplementation(async (command: unknown, payload?: unknown) => {
      if (command === 'versions_catalog') return catalog();
      if (command === 'instances_list') return [instance()];
      if (command === 'instances_delete') {
        expect(payload).toEqual({ instanceId: 'my-pvp' });
        return [];
      }
      if (command === 'installs_list') return [];
      throw new Error(`Unexpected command ${String(command)}`);
    });
    render(<VersionsPage />);
    await screen.findByText('My PvP');

    fireEvent.click(screen.getByRole('button', { name: /^删除$/ }));
    expect(mockedInvoke).not.toHaveBeenCalledWith('instances_delete', expect.anything());
    fireEvent.click(screen.getByRole('button', { name: /确认删除/ }));
    await waitFor(() => {
      expect(mockedInvoke).toHaveBeenCalledWith('instances_delete', { instanceId: 'my-pvp' });
    });
    await waitFor(() => {
      expect(screen.queryByText('My PvP', { selector: 'strong' })).not.toBeInTheDocument();
    });
    expect(screen.getByText(/已删除实例“My PvP”/)).toBeInTheDocument();
  });

  it('shows a real catalog error, disables creation, and recovers after retry', async () => {
    let attempts = 0;
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'instances_list') return [];
      if (command === 'versions_catalog') {
        attempts++;
        if (attempts === 1) throw new Error('Mojang 官方版本目录网络不可用');
        return catalog();
      }
      if (command === 'installs_list') return [];
      throw new Error(`Unexpected command ${String(command)}`);
    });
    render(<VersionsPage />);

    expect(await screen.findByText('Mojang 官方版本目录网络不可用')).toBeInTheDocument();
    expect(screen.queryByRole('option', { name: /1\.8\.9-11\.15\.1\.2318/ })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: /创建实例/ })).toBeDisabled();
    expect(screen.getByLabelText(/Forge 版本/)).toBeDisabled();

    fireEvent.click(screen.getByRole('button', { name: /重新获取版本目录/ }));
    expect(await screen.findByRole('option', { name: '1.8.9-11.15.1.2318（项目目标）' })).toBeInTheDocument();
    expect(screen.getByText('1.21.4')).toBeInTheDocument();
  });

  it('starts a real installation and shows real progress for the managed instance', async () => {
    const job = {
      instanceId: 'my-pvp', instanceName: 'My PvP', state: 'running', stage: 'preparing', message: '准备安装 Minecraft 1.8.9 与 Forge…',
      completedTasks: 0, totalTasks: 0, percent: 0, startedAt: 1, finishedAt: null, error: null, logPath: 'C:/instances/my-pvp/logs/install.log',
    };
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'versions_catalog') return catalog();
      if (command === 'instances_list') return [instance()];
      if (command === 'installs_list') return [];
      if (command === 'instances_install') return job;
      throw new Error(`Unexpected command ${String(command)}`);
    });
    render(<VersionsPage />);
    expect(await screen.findByText('My PvP')).toBeInTheDocument();
    const installButton = screen.getByRole('button', { name: /安装游戏/ });
    expect(installButton).not.toBeDisabled();
    fireEvent.click(installButton);
    await waitFor(() => {
      expect(mockedInvoke).toHaveBeenCalledWith('instances_install', { instanceId: 'my-pvp' });
    });
    expect(await screen.findByText(/已开始安装“My PvP”/)).toBeInTheDocument();
    expect(screen.getByRole('progressbar', { name: 'My PvP 安装进度' })).toHaveAttribute('aria-valuenow', '0');
    expect(screen.getByRole('button', { name: /正在安装/ })).toBeDisabled();
  });

  it('shows a real launch error when no Microsoft account is logged in', async () => {
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'versions_catalog') return catalog();
      if (command === 'instances_list') return [instance({ installState: 'installed' })];
      if (command === 'installs_list') return [];
      if (command === 'launch_game') throw new Error('还没有已保存的 Microsoft 账号，请先在 Accounts 中登录');
      throw new Error(`Unexpected command ${String(command)}`);
    });
    render(<VersionsPage />);
    await screen.findByText('My PvP');
    expect(screen.getByText('游戏文件已安装')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /启动游戏/ }));
    expect(await screen.findByRole('alert')).toHaveTextContent('还没有已保存的 Microsoft 账号');
  });
});