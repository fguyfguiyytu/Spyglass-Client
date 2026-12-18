import { beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { invoke } from '@tauri-apps/api/core';
import { listen } from '@tauri-apps/api/event';
import { DownloadsPage, describeInstallStage, formatBytes, formatEta, formatSpeed } from './DownloadsPage';
import type { DownloadTask, InstallJob } from '../../types/downloads';

vi.mock('@tauri-apps/api/core', () => ({ invoke: vi.fn() }));
vi.mock('@tauri-apps/api/event', () => ({ listen: vi.fn() }));

const mockedInvoke = vi.mocked(invoke);
const mockedListen = vi.mocked(listen);
const handlers: Record<string, (event: { payload: unknown }) => void> = {};

const DOWNLOADING: DownloadTask = {
  id: 'dl-1',
  label: 'Minecraft 1.8.9 客户端',
  relativePath: 'instances/pvp/versions/1.8.9/1.8.9.jar',
  state: 'downloading',
  downloadedBytes: 512 * 1024,
  totalBytes: 1024 * 1024,
  speedBps: 262144,
  etaSeconds: 2,
  attempts: 1,
  verified: false,
  error: null,
};

const JOB: InstallJob = {
  instanceId: 'my-pvp',
  instanceName: 'My PvP',
  state: 'running',
  stage: 'downloading_minecraft',
  message: '正在下载并校验 Minecraft 1.8.9 文件 (10/758)',
  completedTasks: 10,
  totalTasks: 758,
  percent: 12,
  startedAt: 100,
  finishedAt: null,
  error: null,
  logPath: 'C:/instances/my-pvp/logs/install.log',
};

describe('DownloadsPage real queue and installer status', () => {
  beforeEach(() => {
    mockedInvoke.mockReset();
    mockedListen.mockReset();
    Object.keys(handlers).forEach((key) => delete handlers[key]);
    mockedListen.mockImplementation(async (name: string, handler: unknown) => {
      handlers[name] = handler as (event: { payload: unknown }) => void;
      return () => {};
    });
  });

  it('shows honest empty states and formats progress helpers', async () => {
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'downloads_list' || command === 'installs_list') return [];
      throw new Error(`Unexpected ${String(command)}`);
    });
    render(<DownloadsPage />);
    expect(await screen.findByText('还没有安装任务')).toBeInTheDocument();
    expect(screen.getByText('暂无下载记录')).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 2, name: '下载与安装' })).toBeInTheDocument();
    expect(formatBytes(1536)).toBe('1.5 KB');
    expect(formatSpeed(2048)).toBe('2.0 KB/s');
    expect(formatEta(125)).toBe('2 分 05 秒');
    expect(describeInstallStage('install_forge')).toBe('安装 Forge');
  });

  it('renders real backend tasks and updates from Tauri progress events', async () => {
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'downloads_list') return [DOWNLOADING];
      if (command === 'installs_list') return [JOB];
      throw new Error(`Unexpected ${String(command)}`);
    });
    render(<DownloadsPage />);

    expect(await screen.findByText('Minecraft 1.8.9 客户端')).toBeInTheDocument();
    expect(await screen.findByText('My PvP')).toBeInTheDocument();
    expect(screen.getByText('正在下载并校验 Minecraft 1.8.9 文件 (10/758)')).toBeInTheDocument();
    expect(screen.getByText('已校验文件 10 / 758')).toBeInTheDocument();
    expect(screen.getByRole('progressbar', { name: 'My PvP 安装进度' })).toHaveAttribute('aria-valuenow', '12');
    expect(screen.getByText(/256 KB\/s/)).toBeInTheDocument();
    expect(screen.queryByText('已校验')).not.toBeInTheDocument();

    await act(async () => {
      handlers['download-progress']?.({
        payload: { ...DOWNLOADING, state: 'completed', downloadedBytes: 1024 * 1024, totalBytes: 1024 * 1024, speedBps: 0, etaSeconds: 0, verified: true } satisfies DownloadTask,
      });
      handlers['install-progress']?.({
        payload: { ...JOB, state: 'completed', stage: 'complete', message: 'Minecraft 1.8.9 + Forge 11.15.1.2318 安装并校验完成', percent: 100, finishedAt: 200 } satisfies InstallJob,
      });
    });

    expect(screen.getByText('SHA 校验通过')).toBeInTheDocument();
    expect(screen.getByText('安装完成')).toBeInTheDocument();
    expect(screen.getByText('Minecraft 1.8.9 + Forge 11.15.1.2318 安装并校验完成')).toBeInTheDocument();
    expect(screen.getByRole('progressbar', { name: 'My PvP 安装进度' })).toHaveAttribute('aria-valuenow', '100');
  });

  it('shows failed install and download errors honestly', async () => {
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'downloads_list') {
        return [{ ...DOWNLOADING, state: 'failed', error: 'SHA-1 校验失败，已丢弃临时文件且未写入目标位置', attempts: 1, verified: false }];
      }
      if (command === 'installs_list') {
        return [{ ...JOB, state: 'failed', stage: 'failed', percent: 72, error: '官方 Forge 安装器失败，退出码 Some(1)' }];
      }
      throw new Error(`Unexpected ${String(command)}`);
    });
    render(<DownloadsPage />);
    expect(await screen.findByText('官方 Forge 安装器失败，退出码 Some(1)')).toBeInTheDocument();
    expect(screen.getByText('SHA-1 校验失败，已丢弃临时文件且未写入目标位置')).toBeInTheDocument();
    expect(screen.getByText('安装失败')).toBeInTheDocument();
    expect(screen.getByText('1 次尝试')).toBeInTheDocument();
  });

  it('surfaces backend list failures and lets the user retry', async () => {
    let calls = 0;
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'downloads_list' || command === 'installs_list') {
        calls++;
        if (calls <= 2) throw new Error('下载状态后端不可用');
        return command === 'downloads_list' ? [] : [];
      }
      throw new Error(`Unexpected ${String(command)}`);
    });
    render(<DownloadsPage />);
    expect(await screen.findByRole('alert')).toHaveTextContent('下载状态后端不可用');
    fireEvent.click(screen.getByRole('button', { name: /刷新/ }));
    expect(await screen.findByText('还没有安装任务')).toBeInTheDocument();
  });
});
