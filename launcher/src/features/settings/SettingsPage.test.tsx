import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { invoke } from '@tauri-apps/api/core';
import { SettingsPage, splitArguments } from './SettingsPage';
import type { JavaDetectionResult, JavaRuntime, LauncherSettings, SettingsView } from '../../types/settings';

vi.mock('@tauri-apps/api/core', () => ({
  invoke: vi.fn(),
}));

const mockedInvoke = vi.mocked(invoke);

const JAVA8: JavaRuntime = {
  path: 'D:\\JDK8\\bin\\java.exe',
  version: '1.8.0_504',
  major: 8,
  vendor: 'Eclipse Temurin',
  architecture: 'x64',
  java8Compatible: true,
};

const JAVA17: JavaRuntime = {
  path: 'C:\\Program Files\\Java\\jdk-17\\bin\\java.exe',
  version: '17.0.12',
  major: 17,
  vendor: 'Microsoft OpenJDK',
  architecture: 'x64',
  java8Compatible: false,
};

function settings(): LauncherSettings {
  return {
    manifestVersion: 1,
    windowWidth: 854,
    windowHeight: 480,
    javaPath: null,
    minMemoryMb: 256,
    maxMemoryMb: 1024,
    jvmArguments: [],
    gameDirectory: null,
    cacheDirectory: null,
  };
}

function view(overrides: Partial<LauncherSettings> = {}, warning: string | null = null): SettingsView {
  return {
    settings: { ...settings(), ...overrides },
    defaultGameDirectory: 'C:\\Users\\Test\\AppData\\Roaming\\com.spyglass.launcher\\minecraft',
    defaultCacheDirectory: 'C:\\Users\\Test\\AppData\\Roaming\\com.spyglass.launcher\\cache',
    warning,
  };
}

function detection(runtimes: JavaRuntime[] = [JAVA8, JAVA17], selectedPath: string | null = JAVA8.path, warning: string | null = null): JavaDetectionResult {
  return { runtimes, selectedPath, warning };
}

function standardMock(initial = view()) {
  mockedInvoke.mockImplementation(async (command: unknown, payload?: unknown) => {
    if (command === 'settings_get') return initial;
    if (command === 'java_detect') return detection();
    if (command === 'java_inspect') return JAVA8;
    if (command === 'settings_save') {
      const next = (payload as { settings: LauncherSettings }).settings;
      return { ...initial, settings: next, warning: null };
    }
    throw new Error(`Unexpected command ${String(command)}`);
  });
}

describe('SettingsPage', () => {
  beforeEach(() => {
    mockedInvoke.mockReset();
  });

  it('loads persisted values and saves the updated game window dimensions', async () => {
    standardMock();
    render(<SettingsPage />);
    const width = await screen.findByLabelText(/游戏窗口宽度/);
    expect(width).toHaveValue(854);
    expect(screen.getByRole('button', { name: '保存设置' })).toBeDisabled();

    fireEvent.change(width, { target: { value: '1280' } });
    expect(screen.getByText('有未保存的更改')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: '保存设置' }));

    await waitFor(() => {
      expect(mockedInvoke).toHaveBeenCalledWith('settings_save', {
        settings: expect.objectContaining({ windowWidth: 1280, windowHeight: 480 }),
      });
    });
    expect(await screen.findByText(/设置已保存到启动器配置目录/)).toBeInTheDocument();
    expect(screen.getByLabelText(/游戏窗口宽度/)).toHaveValue(1280);
  });

  it('shows real detected runtimes and only allows selecting Java 8 compatible runtimes', async () => {
    standardMock();
    render(<SettingsPage />);
    await screen.findByLabelText(/游戏窗口宽度/);
    fireEvent.click(screen.getByRole('button', { name: 'Java' }));

    expect(await screen.findByText('Eclipse Temurin 1.8.0_504')).toBeInTheDocument();
    expect(screen.getByText('Microsoft OpenJDK 17.0.12')).toBeInTheDocument();
    const compatibility = screen.getAllByText('兼容 MC 1.8.9');
    expect(compatibility.length).toBeGreaterThan(0);
    expect(screen.getByText('不兼容 1.8.9')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '不可用' })).toBeDisabled();
    const useButtons = screen.getAllByRole('button', { name: '使用' });
    expect(useButtons).toHaveLength(1);

    fireEvent.click(useButtons[0]);
    fireEvent.click(screen.getByRole('button', { name: '保存设置' }));
    await waitFor(() => {
      expect(mockedInvoke).toHaveBeenCalledWith('settings_save', {
        settings: expect.objectContaining({ javaPath: JAVA8.path }),
      });
    });
  });

  it('rejects an incompatible manually specified Java runtime and keeps the draft unselected', async () => {
    standardMock();
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'settings_get') return view();
      if (command === 'java_detect') return detection([JAVA8], JAVA8.path);
      if (command === 'java_inspect') return JAVA17;
      throw new Error(`Unexpected command ${String(command)}`);
    });
    render(<SettingsPage />);
    await screen.findByLabelText(/游戏窗口宽度/);
    fireEvent.click(screen.getByRole('button', { name: 'Java' }));
    fireEvent.change(screen.getByLabelText(/手动指定 java\.exe 路径/), {
      target: { value: JAVA17.path },
    });
    fireEvent.click(screen.getByRole('button', { name: '验证并选择' }));

    expect(await screen.findByText(/Minecraft 1.8\.9 需要 Java 8，不能使用该运行时/)).toBeInTheDocument();
    expect(screen.getByText(/当前选择：自动选择兼容的 Java 8/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '保存设置' })).toBeDisabled();
  });

  it('saves min/max memory through the backend settings command', async () => {
    standardMock();
    render(<SettingsPage />);
    await screen.findByLabelText(/游戏窗口宽度/);
    fireEvent.click(screen.getByRole('button', { name: 'Memory' }));
    fireEvent.change(screen.getByLabelText(/最大内存/), { target: { value: '4096' } });
    expect(screen.getByText('256 MB 初始 / 4096 MB 最大')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: '保存设置' }));
    await waitFor(() => {
      expect(mockedInvoke).toHaveBeenCalledWith('settings_save', {
        settings: expect.objectContaining({ minMemoryMb: 256, maxMemoryMb: 4096 }),
      });
    });
  });

  it('shows the real backend rejection for dangerous JVM arguments and clears custom arguments on reset', async () => {
    standardMock();
    mockedInvoke.mockImplementation(async (command: unknown, payload?: unknown) => {
      if (command === 'settings_get') return view();
      if (command === 'java_detect') return detection([JAVA8], JAVA8.path);
      if (command === 'settings_save') {
        const next = (payload as { settings: LauncherSettings }).settings;
        if (next.jvmArguments.some((argument) => argument.toLowerCase().startsWith('-javaagent'))) {
          throw new Error('出于安全原因不允许使用 JVM 参数：-javaagent:evil.jar');
        }
        return view({ jvmArguments: next.jvmArguments });
      }
      throw new Error(`Unexpected command ${String(command)}`);
    });
    render(<SettingsPage />);
    await screen.findByLabelText(/游戏窗口宽度/);
    fireEvent.click(screen.getByRole('button', { name: 'JVM Arguments' }));
    const textarea = screen.getByLabelText(/自定义 JVM 参数/);
    fireEvent.change(textarea, { target: { value: '-javaagent:evil.jar\n-XX:+UseG1GC' } });
    fireEvent.click(screen.getByRole('button', { name: '保存设置' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('出于安全原因不允许使用 JVM 参数');
    expect(screen.queryByText(/设置已保存到启动器配置目录/)).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /恢复默认参数/ }));
    expect(textarea).toHaveValue('');
    expect(splitArguments(' -Xmx2G \n\n -XX:+UseG1GC ')).toEqual(['-Xmx2G', '-XX:+UseG1GC']);
  });

  it('shows an honest warning when the stored settings file is unreadable', async () => {
    standardMock(view({}, 'settings.json 损坏或格式未知，当前使用默认值且未覆盖原文件'));
    render(<SettingsPage />);
    expect(await screen.findByText(/settings\.json 损坏或格式未知/)).toBeInTheDocument();
    expect(screen.getByLabelText(/游戏窗口宽度/)).toHaveValue(854);
  });
});
