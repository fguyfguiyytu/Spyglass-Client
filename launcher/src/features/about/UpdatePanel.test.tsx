import { beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { invoke } from '@tauri-apps/api/core';
import { listen } from '@tauri-apps/api/event';
import {
  UpdatePanel,
  describeAssetKind,
  formatPublishedAt,
  formatUpdateBytes,
} from './UpdatePanel';
import type {
  UpdateCheckResult,
  UpdateDownloadResult,
  UpdateProgress,
} from '../../types/updater';

vi.mock('@tauri-apps/api/core', () => ({ invoke: vi.fn() }));
vi.mock('@tauri-apps/api/event', () => ({ listen: vi.fn() }));

const mockedInvoke = vi.mocked(invoke);
const mockedListen = vi.mocked(listen);

const UP_TO_DATE: UpdateCheckResult = {
  currentVersion: '0.1.0',
  latestVersion: '0.1.0',
  updateAvailable: false,
  isPrerelease: true,
  tagName: 'v0.1.0',
  releaseName: 'Spyglass Client v0.1.0 (Prerelease)',
  publishedAt: '2026-12-18T12:31:13Z',
  releaseNotes: '',
  releaseUrl: 'https://github.com/fguyfguiyytu/Spyglass-Client/releases/tag/v0.1.0',
  asset: {
    name: 'Spyglass.Launcher_0.1.0_x64-setup.exe',
    kind: 'nsis',
    sizeBytes: 3836978,
    sha256: 'd51e635983889d3b28344954d583b6746aab15fe0aee25c53bc36cca94da9b9e',
    downloadUrl: 'https://github.com/fguyfguiyytu/Spyglass-Client/releases/download/v0.1.0/Spyglass.Launcher_0.1.0_x64-setup.exe',
  },
};

const AVAILABLE: UpdateCheckResult = {
  currentVersion: '0.1.0',
  latestVersion: '0.2.0',
  updateAvailable: true,
  isPrerelease: true,
  tagName: 'v0.2.0',
  releaseName: 'Spyglass Client v0.2.0',
  publishedAt: '2026-12-20T08:30:00Z',
  releaseNotes: '## Highlights\n- Faster startup\n- Update system',
  releaseUrl: 'https://github.com/fguyfguiyytu/Spyglass-Client/releases/tag/v0.2.0',
  asset: {
    name: 'Spyglass.Launcher_0.2.0_x64-setup.exe',
    kind: 'nsis',
    sizeBytes: 123456,
    sha256: 'a'.repeat(64),
    downloadUrl: 'https://github.com/fguyfguiyytu/Spyglass-Client/releases/download/v0.2.0/Spyglass.Launcher_0.2.0_x64-setup.exe',
  },
};

const DOWNLOADED: UpdateDownloadResult = {
  version: '0.2.0',
  fileName: 'Spyglass.Launcher_0.2.0_x64-setup.exe',
  relativePath: 'updates/Spyglass.Launcher_0.2.0_x64-setup.exe',
  sizeBytes: 123456,
  sha256: 'a'.repeat(64),
  kind: 'nsis',
  releaseUrl: AVAILABLE.releaseUrl,
};

describe('UpdatePanel real update flow', () => {
  let progressHandler: ((event: { payload: UpdateProgress }) => void) | null = null;

  beforeEach(() => {
    mockedInvoke.mockReset();
    mockedListen.mockReset();
    progressHandler = null;
    mockedListen.mockImplementation(async (name: string, handler: unknown) => {
      if (name === 'update-progress') progressHandler = handler as (event: { payload: UpdateProgress }) => void;
      return () => {};
    });
  });

  it('checks automatically and reports the real latest prerelease as up to date', async () => {
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'updates_check') return UP_TO_DATE;
      throw new Error(`Unexpected command: ${String(command)}`);
    });
    render(<UpdatePanel currentVersion="0.1.0" />);

    expect(screen.getByText('正在检查更新…')).toBeInTheDocument();
    await waitFor(() => expect(screen.getByTestId('update-status')).toHaveTextContent('已是最新版本 v0.1.0'));
    expect(screen.getByTestId('update-status')).toHaveTextContent('预发布渠道');
    expect(screen.getByText(/当前 v0\.1\.0/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /下载并校验更新/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    expect(mockedInvoke).toHaveBeenCalledWith('updates_check');
  });

  it('shows update details, streams progress, then requires confirmation before launching installer', async () => {
    let resolveDownload!: (value: UpdateDownloadResult) => void;
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'updates_check') return AVAILABLE;
      if (command === 'updates_download') {
        return new Promise<UpdateDownloadResult>((resolve) => {
          resolveDownload = resolve;
        });
      }
      if (command === 'updates_run_installer') {
        return { message: '已启动安装程序，请按安装向导完成更新；启动器不会在后台静默覆盖正在运行的程序。' };
      }
      throw new Error(`Unexpected command: ${String(command)}`);
    });
    render(<UpdatePanel currentVersion="0.1.0" />);

    expect(await screen.findByText('v0.2.0')).toBeInTheDocument();
    expect(screen.getByText('预发布')).toBeInTheDocument();
    expect(screen.getByText('Spyglass Client v0.2.0')).toBeInTheDocument();
    expect(screen.getByLabelText('更新说明').textContent).toBe(AVAILABLE.releaseNotes);
    expect(screen.getByText(/NSIS 安装程序/)).toBeInTheDocument();
    expect(screen.getByText(`Spyglass.Launcher_0.2.0_x64-setup.exe`)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: '下载并校验更新' }));
    await waitFor(() => expect(mockedListen).toHaveBeenCalledWith('update-progress', expect.any(Function)));
    expect(mockedInvoke).toHaveBeenCalledWith('updates_download');
    const progressbar = screen.getByRole('progressbar', { name: '更新下载进度' });
    expect(progressbar).toHaveAttribute('aria-valuenow', '0');
    expect(screen.getByRole('button', { name: /正在下载并校验/ })).toBeDisabled();

    act(() => {
      progressHandler?.({ payload: { downloadedBytes: 64256, totalBytes: 123456, percent: 52 } });
    });
    expect(progressbar).toHaveAttribute('aria-valuenow', '52');
    expect(screen.getByText(/52%/)).toBeInTheDocument();

    await act(async () => {
      resolveDownload(DOWNLOADED);
    });
    expect(await screen.findByRole('button', { name: '运行安装程序' })).toBeInTheDocument();
    expect(screen.queryByRole('progressbar', { name: '更新下载进度' })).not.toBeInTheDocument();
    expect(screen.getByText(/保存于启动器数据目录/)).toBeInTheDocument();
    expect(mockedInvoke).not.toHaveBeenCalledWith('updates_run_installer');

    fireEvent.click(screen.getByRole('button', { name: '运行安装程序' }));
    expect(await screen.findByRole('group', { name: '确认运行更新安装程序' })).toHaveTextContent('将运行刚下载并通过 SHA-256 校验的安装程序');
    expect(mockedInvoke).not.toHaveBeenCalledWith('updates_run_installer');
    fireEvent.click(screen.getByRole('button', { name: '取消' }));
    expect(screen.queryByRole('button', { name: '确认运行' })).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: '运行安装程序' }));
    fireEvent.click(await screen.findByRole('button', { name: '确认运行' }));
    await waitFor(() => expect(mockedInvoke).toHaveBeenCalledWith('updates_run_installer'));
    expect(await screen.findByText(/已启动安装程序，请按安装向导完成更新/)).toBeInTheDocument();
    // Running an installer is not reported as an installed update.
    expect(screen.queryByText(/已更新到/)).not.toBeInTheDocument();
  });

  it('reports real download/checksum failures and allows retrying', async () => {
    let downloadCalls = 0;
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'updates_check') return AVAILABLE;
      if (command === 'updates_download') {
        downloadCalls++;
        if (downloadCalls === 1) throw new Error('更新安装包未通过 SHA-256 校验，已丢弃临时文件（SHA-256 校验失败）');
        return DOWNLOADED;
      }
      if (command === 'updates_run_installer') throw new Error('更新安装包完整性复验失败，已拒绝运行；请重新下载');
      throw new Error(`Unexpected command: ${String(command)}`);
    });
    render(<UpdatePanel currentVersion="0.1.0" />);
    await screen.findByText('v0.2.0');

    fireEvent.click(screen.getByRole('button', { name: '下载并校验更新' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('更新安装包未通过 SHA-256 校验');
    expect(screen.getByRole('alert')).toHaveTextContent('已丢弃临时文件');
    const retry = screen.getByRole('button', { name: '下载并校验更新' });
    expect(retry).not.toBeDisabled();
    expect(screen.queryByRole('button', { name: '运行安装程序' })).not.toBeInTheDocument();

    fireEvent.click(retry);
    expect(await screen.findByRole('button', { name: '运行安装程序' })).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    expect(downloadCalls).toBe(2);

    fireEvent.click(screen.getByRole('button', { name: '运行安装程序' }));
    fireEvent.click(await screen.findByRole('button', { name: '确认运行' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('无法启动更新安装程序');
    expect(screen.getByRole('alert')).toHaveTextContent('更新安装包完整性复验失败');
  });

  it('surfaces update check failures and retries against the backend', async () => {
    let calls = 0;
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'updates_check') {
        calls++;
        if (calls === 1) throw new Error('GitHub 更新接口暂时拒绝请求（HTTP 403，可能触发匿名访问限流），请稍后再试');
        return UP_TO_DATE;
      }
      throw new Error(`Unexpected command: ${String(command)}`);
    });
    render(<UpdatePanel currentVersion="0.1.0" />);

    expect(await screen.findByRole('alert')).toHaveTextContent('无法检查更新');
    expect(screen.getByRole('alert')).toHaveTextContent('GitHub 更新接口暂时拒绝请求');
    fireEvent.click(screen.getByRole('button', { name: '检查更新' }));
    await waitFor(() => expect(screen.getByTestId('update-status')).toHaveTextContent('已是最新版本 v0.1.0'));
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    expect(calls).toBe(2);
  });

  it('shows an honest warning and disables download when no Windows asset exists', async () => {
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'updates_check') return { ...AVAILABLE, asset: null };
      throw new Error(`Unexpected command: ${String(command)}`);
    });
    render(<UpdatePanel currentVersion="0.1.0" />);

    expect(await screen.findByText(/该版本未提供适用于 Windows x64 的安装包/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '下载并校验更新' })).toBeDisabled();
  });

  it('opens the fixed releases page through the backend allowlist and reports failures', async () => {
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'updates_check') return UP_TO_DATE;
      if (command === 'open_project_link') throw new Error('无法调用系统默认浏览器打开项目链接');
      throw new Error(`Unexpected command: ${String(command)}`);
    });
    render(<UpdatePanel currentVersion="0.1.0" autoCheck={false} />);
    expect(mockedInvoke).not.toHaveBeenCalledWith('updates_check');

    fireEvent.click(screen.getByRole('button', { name: '打开发布页' }));
    await waitFor(() => expect(mockedInvoke).toHaveBeenCalledWith('open_project_link', { resource: 'releases' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('无法打开项目发布页');
    expect(screen.getByRole('alert')).toHaveTextContent('无法调用系统默认浏览器打开项目链接');
  });

  it('formats sizes and asset metadata without inventing values', () => {
    expect(formatUpdateBytes(0)).toBe('0 B');
    expect(formatUpdateBytes(1536)).toBe('1.5 KB');
    expect(formatUpdateBytes(3836978)).toBe('3.7 MB');
    expect(formatPublishedAt('')).toBe('');
    expect(formatPublishedAt('not-a-date')).toBe('not-a-date');
    expect(formatPublishedAt('2026-12-18T12:31:13Z')).not.toBe('not-a-date');
    expect(describeAssetKind('nsis')).toBe('NSIS 安装程序');
    expect(describeAssetKind('msi')).toBe('MSI 安装包');
    expect(describeAssetKind('portable')).toBe('便携版可执行文件');
    expect(describeAssetKind('other')).toBe('other');
  });
});
