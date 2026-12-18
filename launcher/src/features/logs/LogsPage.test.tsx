import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { invoke } from '@tauri-apps/api/core';
import {
  LogsPage,
  classifyLogLine,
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
    if (command === 'logs_export') {
      return { fileName: 'spyglass-logs-1.zip', relativePath: 'logs/exports/spyglass-logs-1.zip', sizeBytes: 2048, includedFiles: entries.length };
    }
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
    expect(classifyLogLine('[12:00:00] [Client thread/ERROR]: boom')).toBe('ERROR');
    expect(classifyLogLine('[12:00:00] [Client thread/WARN]: slow')).toBe('WARN');
    expect(classifyLogLine('[INFO] [launcher] started')).toBe('INFO');
    expect(classifyLogLine('plain crash line')).toBe('OTHER');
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

  it('searches files and filters displayed log lines by keyword and level', async () => {
    const multi = '[170] [INFO] [launcher] started\n[171] [WARN] [downloads] slow response\n[172] [ERROR] [game] launch failed\nplain crash line';
    const base = mockLogs();
    mockedInvoke.mockImplementation(async (command: unknown, args?: unknown) => {
      if (command === 'logs_read' && (args as { entryId?: string })?.entryId === CRASH.id) {
        return { entry: CRASH, content: multi, truncated: false } satisfies LogReadResult;
      }
      return base(command, args);
    });
    render(<LogsPage />);
    await waitFor(() => expect(screen.getByLabelText('日志文本内容')).toBeInTheDocument());
    expect(screen.getByLabelText('日志文本内容').textContent).toBe(multi);
    expect(screen.getByText('共 4 行')).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('搜索当前日志内容'), { target: { value: 'FAILED' } });
    expect(screen.getByLabelText('日志文本内容')).toHaveTextContent('[172] [ERROR] [game] launch failed');
    expect(screen.getByLabelText('日志文本内容')).not.toHaveTextContent('slow response');
    expect(screen.getByText('显示 1 / 4 行')).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('日志级别筛选'), { target: { value: 'ERROR' } });
    expect(screen.getByText('显示 1 / 4 行')).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('搜索当前日志内容'), { target: { value: 'slow' } });
    expect(screen.getByText('当前筛选条件下没有匹配的日志行。')).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('日志级别筛选'), { target: { value: 'all' } });
    expect(screen.getByLabelText('日志文本内容')).toHaveTextContent('slow response');

    fireEvent.change(screen.getByLabelText('搜索日志文件'), { target: { value: 'PvP 1.8.9' } });
    expect(await screen.findByText('3 / 4 个文件')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /启动器运行日志/ })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: /安装日志/ })).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('搜索日志文件'), { target: { value: '不存在的日志xyz' } });
    expect(screen.getByText('没有匹配的日志')).toBeInTheDocument();
    expect(screen.getByText('0 / 4 个文件')).toBeInTheDocument();
  });

  it('toggles live follow and polls the selected log periodically', async () => {
    let readCalls = 0;
    const base = mockLogs();
    mockedInvoke.mockImplementation(async (command: unknown, args?: unknown) => {
      if (command === 'logs_read') {
        readCalls++;
        const entryId = (args as { entryId?: string })?.entryId ?? '';
        return { entry: entryId === CRASH.id ? CRASH : LAUNCHER, content: CONTENTS[entryId]?.content ?? '', truncated: false };
      }
      return base(command, args);
    });
    render(<LogsPage />);
    expect(await screen.findByText(CONTENTS[CRASH.id].content)).toBeInTheDocument();
    const initialCalls = readCalls;
    const followButton = screen.getByRole('button', { name: '实时跟随' });
    expect(followButton).toHaveAttribute('aria-pressed', 'false');
    fireEvent.click(followButton);
    const activeButton = screen.getByRole('button', { name: '实时跟随中' });
    expect(activeButton).toHaveAttribute('aria-pressed', 'true');
    await waitFor(() => expect(readCalls).toBeGreaterThanOrEqual(initialCalls + 2), { timeout: 2500 });
    expect(screen.getByText(CONTENTS[CRASH.id].content)).toBeInTheDocument();
    fireEvent.click(activeButton);
    expect(screen.getByRole('button', { name: '实时跟随' })).toHaveAttribute('aria-pressed', 'false');
    const callsAfterStop = readCalls;
    await new Promise((resolve) => window.setTimeout(resolve, 1100));
    expect(readCalls).toBe(callsAfterStop);
  });

  it('exports all or selected logs and shows the managed archive result', async () => {
    mockLogs();
    render(<LogsPage />);
    expect(await screen.findByText(CONTENTS[CRASH.id].content)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: '导出全部' }));
    expect(await screen.findByText(/已导出 4 个日志到 logs\/exports\/spyglass-logs-1\.zip（2\.0 KB）。/)).toBeInTheDocument();
    expect(mockedInvoke).toHaveBeenCalledWith('logs_export', { entryId: null });

    fireEvent.click(screen.getByRole('button', { name: '导出' }));
    await waitFor(() => expect(mockedInvoke).toHaveBeenCalledWith('logs_export', { entryId: CRASH.id }));
    expect(screen.getByText(/已导出 4 个日志到/)).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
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
      if (command === 'logs_export') return { fileName: 'x.zip', relativePath: 'logs/exports/x.zip', sizeBytes: 1, includedFiles: 1 };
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
