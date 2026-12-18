import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { invoke } from '@tauri-apps/api/core';
import {
  LogsPage,
  describeLogCategory,
  describeLogTitle,
  formatLogBytes,
  formatLogTimestamp,
} from './LogsPage';
import type { LogFileEntry, LogReadResult } from '../../types/logs';

vi.mock('@tauri-apps/api/core', () => ({ invoke: vi.fn() }));

const mockedInvoke = vi.mocked(invoke);

const LAUNCHER: LogFileEntry = {
  id: 'launcher:launcher.log',
  category: 'launcher',
  title: 'Launcher runtime log',
  instanceId: null,
  instanceName: null,
  relativePath: 'logs/launcher.log',
  sizeBytes: 1536,
  modifiedAtMs: 1_700_000_000_000,
};

const INSTALL: LogFileEntry = {
  id: 'instance:pvp:install:install.log',
  category: 'install',
  title: 'Installer log',
  instanceId: 'pvp',
  instanceName: 'PvP 1.8.9',
  relativePath: 'instances/pvp/logs/install.log',
  sizeBytes: 4096,
  modifiedAtMs: 1_700_000_100_000,
};

const GAME: LogFileEntry = {
  id: 'instance:pvp:game:game-123.log',
  category: 'game',
  title: 'Game output log',
  instanceId: 'pvp',
  instanceName: 'PvP 1.8.9',
  relativePath: 'instances/pvp/logs/game-123.log',
  sizeBytes: 512,
  modifiedAtMs: 1_700_000_200_000,
};

const CRASH: LogFileEntry = {
  id: 'instance:pvp:crash:crash-2026-12-18_12.00.00-client.txt',
  category: 'crash',
  title: 'Crash report 2026-12-18_12.00.00-client',
  instanceId: 'pvp',
  instanceName: 'PvP 1.8.9',
  relativePath: 'instances/pvp/crash-reports/crash-2026-12-18_12.00.00-client.txt',
  sizeBytes: 2048,
  modifiedAtMs: 1_700_000_300_000,
};

const ENTRIES = [CRASH, GAME, INSTALL, LAUNCHER];

const CONTENTS: Record<string, { content: string; truncated: boolean }> = {
  [LAUNCHER.id]: { content: '[1700000000000] [INFO] [launcher] Spyglass Launcher 0.1.0 started', truncated: false },
  [INSTALL.id]: { content: '[install] Minecraft files verified', truncated: false },
  [GAME.id]: { content: '[12:00:00] [Client thread/INFO]: Setting user: TestPlayer', truncated: false },
  [CRASH.id]: { content: 'java.lang.RuntimeException: test crash', truncated: false },
};

function mockLogs(entries: LogFileEntry[] = ENTRIES) {
  const implementation = async (command: unknown, args?: unknown): Promise<unknown> => {
    if (command === 'logs_list') return entries;
    if (command === 'logs_read') {
      const entryId = (args as { entryId?: string } | undefined)?.entryId ?? '';
      const entry = entries.find((candidate) => candidate.id === entryId);
      if (!entry) throw new Error('找不到该日志文件或无权读取');
      const content = CONTENTS[entryId] ?? { content: '', truncated: false };
      return { entry, content: content.content, truncated: content.truncated } satisfies LogReadResult;
    }
    if (command === 'logs_reveal') return undefined;
    throw new Error(`Unexpected command: ${String(command)}`);
  };
  mockedInvoke.mockImplementation(implementation);
  return implementation;
}

describe('LogsPage real log viewer', () => {
  beforeEach(() => {
    mockedInvoke.mockReset();
  });

  it('shows an honest empty state and formats log helpers', async () => {
    mockLogs([]);
    render(<LogsPage />);

    expect(await screen.findByText('还没有日志文件')).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 2, name: '日志与崩溃报告' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '筛选：全部' })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.queryByRole('button', { name: /启动器运行日志/ })).not.toBeInTheDocument();
    expect(mockedInvoke).not.toHaveBeenCalledWith('logs_read', expect.anything());
    expect(formatLogBytes(0)).toBe('0 B');
    expect(formatLogBytes(1536)).toBe('1.5 KB');
    expect(formatLogBytes(262144)).toBe('256 KB');
    expect(formatLogTimestamp(0)).toBe('—');
    expect(describeLogTitle(LAUNCHER)).toBe('启动器运行日志');
    expect(describeLogTitle({ ...LAUNCHER, id: 'launcher:backup', relativePath: 'logs/launcher.log.1' })).toBe('启动器运行日志（上一份）');
    expect(describeLogTitle(CRASH)).toBe('崩溃报告 · 2026-12-18_12.00.00-client');
    expect(describeLogCategory('install')).toBe('安装');
    expect(describeLogCategory('unknown')).toBe('unknown');
  });

  it('lists real files, selects the newest log and reads the chosen entry', async () => {
    mockLogs();
    render(<LogsPage />);

    expect(await screen.findByText(CONTENTS[CRASH.id].content)).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 3, name: '崩溃报告 · 2026-12-18_12.00.00-client' })).toBeInTheDocument();
    expect(screen.getByText('4 / 4 个文件')).toBeInTheDocument();
    expect(mockedInvoke).toHaveBeenCalledWith('logs_read', { entryId: CRASH.id });
    expect(screen.getByRole('button', { name: /崩溃报告 · 2026/ })).toHaveAttribute('aria-pressed', 'true');

    fireEvent.click(screen.getByRole('button', { name: /安装日志/ }));
    expect(await screen.findByText(CONTENTS[INSTALL.id].content)).toBeInTheDocument();
    expect(screen.getByText('PvP 1.8.9 · instances/pvp/logs/install.log')).toBeInTheDocument();
    expect(screen.getByText('大小 4.0 KB')).toBeInTheDocument();
    expect(mockedInvoke).toHaveBeenCalledWith('logs_read', { entryId: INSTALL.id });
    expect(screen.getByRole('button', { name: /安装日志/ })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.queryByText(CONTENTS[CRASH.id].content)).not.toBeInTheDocument();
  });

  it('filters by category, auto-selects the first entry and explains truncated or empty logs', async () => {
    const baseImplementation = mockLogs();
    mockedInvoke.mockImplementation(async (command: unknown, args?: unknown) => {
      if (command === 'logs_list') return ENTRIES;
      if (command === 'logs_read') {
        const entryId = (args as { entryId?: string } | undefined)?.entryId;
        if (entryId === LAUNCHER.id) {
          return { entry: LAUNCHER, content: 'only the tail of a very large log', truncated: true } satisfies LogReadResult;
        }
        if (entryId === GAME.id) {
          return { entry: GAME, content: '', truncated: false } satisfies LogReadResult;
        }
      }
      return baseImplementation(command, args);
    });
    render(<LogsPage />);
    expect(await screen.findByText(CONTENTS[CRASH.id].content)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: '筛选：启动器' }));
    expect(await screen.findByText('only the tail of a very large log')).toBeInTheDocument();
    expect(screen.getByText(/仅显示最后 128 KiB 的内容/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /安装日志/ })).not.toBeInTheDocument();
    expect(screen.getByText('1 / 4 个文件')).toBeInTheDocument();
    expect(mockedInvoke).toHaveBeenCalledWith('logs_read', { entryId: LAUNCHER.id });

    fireEvent.click(screen.getByRole('button', { name: '筛选：游戏' }));
    expect(await screen.findByText('该日志文件当前为空。')).toBeInTheDocument();
    expect(screen.queryByText(/仅显示最后 128 KiB 的内容/)).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: /游戏输出日志/ })).toHaveAttribute('aria-pressed', 'true');
    expect(mockedInvoke).toHaveBeenCalledWith('logs_read', { entryId: GAME.id });

    fireEvent.click(screen.getByRole('button', { name: '筛选：安装' }));
    expect(await screen.findByText(CONTENTS[INSTALL.id].content)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /安装日志/ })).toHaveAttribute('aria-pressed', 'true');
  });

  it('requests the managed folder or selected log through the safe reveal command', async () => {
    mockLogs();
    render(<LogsPage />);
    expect(await screen.findByText(CONTENTS[CRASH.id].content)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: '打开日志文件夹' }));
    expect(await screen.findByText('已请求打开启动器日志文件夹。')).toBeInTheDocument();
    expect(mockedInvoke).toHaveBeenCalledWith('logs_reveal', { entryId: null });

    fireEvent.click(screen.getByRole('button', { name: '在文件夹中显示' }));
    expect(await screen.findByText('已请求在资源管理器中显示所选日志。')).toBeInTheDocument();
    expect(mockedInvoke).toHaveBeenCalledWith('logs_reveal', { entryId: CRASH.id });
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('surfaces read and reveal backend errors honestly', async () => {
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'logs_list') return [LAUNCHER];
      if (command === 'logs_read') throw new Error('日志文件已被移除或无权读取');
      if (command === 'logs_reveal') throw new Error('无法打开资源管理器');
      throw new Error(`Unexpected command: ${String(command)}`);
    });
    render(<LogsPage />);

    expect((await screen.findAllByRole('alert')).map((node) => node.textContent).join(' ')).toContain('日志文件已被移除或无权读取');
    expect(screen.getByText('读取日志失败')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: '打开日志文件夹' }));
    expect(await screen.findByText('无法打开日志位置')).toBeInTheDocument();
    expect(screen.getByText('无法打开资源管理器')).toBeInTheDocument();
    expect(screen.queryByText('已请求打开启动器日志文件夹。')).not.toBeInTheDocument();
  });

  it('surfaces list failures and lets the user retry', async () => {
    let listCalls = 0;
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'logs_list') {
        listCalls++;
        if (listCalls === 1) throw new Error('日志列表后端不可用');
        return [LAUNCHER];
      }
      if (command === 'logs_read') return { entry: LAUNCHER, content: CONTENTS[LAUNCHER.id].content, truncated: false };
      throw new Error(`Unexpected command: ${String(command)}`);
    });
    render(<LogsPage />);

    expect(await screen.findByRole('alert')).toHaveTextContent('日志列表后端不可用');
    expect(screen.getByText('暂时无法读取日志列表')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: '重试' }));
    expect(await screen.findByText(CONTENTS[LAUNCHER.id].content)).toBeInTheDocument();
    await waitFor(() => expect(listCalls).toBeGreaterThanOrEqual(2));
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: '筛选：全部' })).toHaveTextContent('1');
  });
});
