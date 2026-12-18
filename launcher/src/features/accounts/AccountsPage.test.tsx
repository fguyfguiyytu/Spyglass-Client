import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { invoke } from '@tauri-apps/api/core';
import { AccountsPage } from './AccountsPage';
import type { AuthStatus } from '../../types/auth';

vi.mock('@tauri-apps/api/core', () => ({
  invoke: vi.fn(),
}));

const mockedInvoke = vi.mocked(invoke);

const ACTIVE_ACCOUNT = {
  id: '0123456789abcdef0123456789abcdef',
  name: 'PlayerOne',
  accountType: 'microsoft',
  active: true,
  needsReauth: false,
};

const SECOND_ACCOUNT = {
  id: 'fedcba9876543210fedcba9876543210',
  name: 'PlayerTwo',
  accountType: 'microsoft',
  active: false,
  needsReauth: true,
};

function configuredStatus(): AuthStatus {
  return {
    configured: true,
    pending: false,
    accounts: [ACTIVE_ACCOUNT, SECOND_ACCOUNT],
    activeAccountId: ACTIVE_ACCOUNT.id,
    setupHint: null,
    redirectUri: 'http://localhost:53682',
  };
}

describe('AccountsPage real data binding', () => {
  beforeEach(() => {
    mockedInvoke.mockReset();
  });

  it('renders account summaries from the backend and switches accounts', async () => {
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'auth_status') return configuredStatus();
      if (command === 'accounts_switch') {
        return {
          ...configuredStatus(),
          accounts: [
            { ...ACTIVE_ACCOUNT, active: false },
            { ...SECOND_ACCOUNT, active: true },
          ],
          activeAccountId: SECOND_ACCOUNT.id,
        };
      }
      throw new Error(`Unexpected command ${String(command)}`);
    });
    render(<AccountsPage />);

    expect(await screen.findByText('PlayerOne')).toBeInTheDocument();
    expect(screen.getByText('http://localhost:53682')).toBeInTheDocument();
    expect(screen.getByText('重定向 URI')).toBeInTheDocument();
    expect(screen.getByText('PlayerTwo')).toBeInTheDocument();
    expect(screen.getByText('当前账号')).toBeInTheDocument();
    expect(screen.getByText('需要重新登录')).toBeInTheDocument();
    const switchButtons = screen.getAllByRole('button', { name: /切换$/ });
    expect(switchButtons[0]).toBeDisabled();
    expect(switchButtons[1]).not.toBeDisabled();

    fireEvent.click(switchButtons[1]);
    await waitFor(() => {
      expect(mockedInvoke).toHaveBeenCalledWith('accounts_switch', { accountId: SECOND_ACCOUNT.id });
    });
    expect(await screen.findByText(/已切换当前 Microsoft 账号/)).toBeInTheDocument();
  });

  it('requires inline confirmation before removing an account', async () => {
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'auth_status') return configuredStatus();
      if (command === 'accounts_remove') {
        return { ...configuredStatus(), accounts: [ACTIVE_ACCOUNT], activeAccountId: ACTIVE_ACCOUNT.id };
      }
      throw new Error(`Unexpected command ${String(command)}`);
    });
    render(<AccountsPage />);
    await screen.findByText('PlayerTwo');

    const removeButtons = screen.getAllByRole('button', { name: /移除$/ });
    fireEvent.click(removeButtons[1]);
    expect(mockedInvoke).not.toHaveBeenCalledWith('accounts_remove', expect.anything());
    fireEvent.click(screen.getByRole('button', { name: /确认移除/ }));
    await waitFor(() => {
      expect(mockedInvoke).toHaveBeenCalledWith('accounts_remove', { accountId: SECOND_ACCOUNT.id });
    });
    await waitFor(() => {
      expect(screen.queryByText('PlayerTwo')).not.toBeInTheDocument();
    });
  });

  it('validates a session using the real backend command', async () => {
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'auth_status') return configuredStatus();
      if (command === 'accounts_validate') return ACTIVE_ACCOUNT;
      throw new Error(`Unexpected command ${String(command)}`);
    });
    render(<AccountsPage />);
    await screen.findByText('PlayerOne');

    fireEvent.click(screen.getAllByRole('button', { name: /验证会话/ })[0]);
    await waitFor(() => {
      expect(mockedInvoke).toHaveBeenCalledWith('accounts_validate', { accountId: ACTIVE_ACCOUNT.id });
    });
    expect(await screen.findByText('会话有效：PlayerOne')).toBeInTheDocument();
  });

  it('keeps a real account action failure visible after reloading account state', async () => {
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'auth_status') return configuredStatus();
      if (command === 'accounts_switch') throw new Error('refresh token revoked');
      throw new Error(`Unexpected command ${String(command)}`);
    });
    render(<AccountsPage />);
    await screen.findByText('PlayerOne');

    fireEvent.click(screen.getAllByRole('button', { name: /切换$/ })[1]);
    expect(await screen.findByText('refresh token revoked')).toBeInTheDocument();
    await waitFor(() => {
      expect(mockedInvoke.mock.calls.filter(([name]) => name === 'auth_status').length).toBeGreaterThanOrEqual(2);
    });
    expect(screen.getByText('refresh token revoked')).toBeInTheDocument();
  });

  it('surfaces real backend errors and keeps Add disabled when OAuth is unconfigured', async () => {
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'auth_status') {
        return {
          configured: false,
          pending: false,
          accounts: [],
          activeAccountId: null,
          setupHint: '请设置 SPYGLASS_MICROSOFT_CLIENT_ID 后重启启动器。',
        };
      }
      if (command === 'auth_begin') throw new Error('OAuth 未配置');
      throw new Error(`Unexpected command ${String(command)}`);
    });
    render(<AccountsPage />);
    expect(await screen.findByText('Microsoft OAuth 尚未配置')).toBeInTheDocument();
    expect(screen.getByText(/SPYGLASS_MICROSOFT_CLIENT_ID/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /添加 Microsoft 账号/ })).toBeDisabled();
    expect(mockedInvoke).not.toHaveBeenCalledWith('auth_begin');
  });

  it('starts the official login command and displays pending copy and cancel action', async () => {
    mockedInvoke.mockImplementation(async (command: unknown) => {
      if (command === 'auth_status') return configuredStatus();
      if (command === 'auth_begin') {
        return {
          authUrl: 'https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize?client_id=test',
          browserOpened: true,
          expiresInSeconds: 300,
          redirectUri: 'http://localhost:53682',
        };
      }
      if (command === 'auth_cancel') return undefined;
      if (command === 'auth_poll') return { status: 'pending', stage: 'waiting_callback', account: null, error: null };
      throw new Error(`Unexpected command ${String(command)}`);
    });
    render(<AccountsPage />);
    await screen.findByText('PlayerOne');

    fireEvent.click(screen.getByRole('button', { name: /添加 Microsoft 账号/ }));
    expect(await screen.findByText('等待 Microsoft 官方登录完成…')).toBeInTheDocument();
    expect(screen.getByLabelText('Microsoft 官方登录链接')).toHaveValue(
      'https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize?client_id=test',
    );
    fireEvent.click(screen.getByRole('button', { name: '取消登录' }));
    await waitFor(() => {
      expect(mockedInvoke).toHaveBeenCalledWith('auth_cancel');
    });
    expect(await screen.findByText('已取消 Microsoft 登录。')).toBeInTheDocument();
  });
});
