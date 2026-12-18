import { useCallback, useEffect, useRef, useState } from 'react';
import { describeError } from '../../services/backend';
import {
  beginMicrosoftLogin,
  cancelMicrosoftLogin,
  fetchAuthStatus,
  pollMicrosoftLogin,
  removeAccount,
  switchAccount,
  validateAccount,
} from '../../services/auth';
import type { AuthBeginResult, AuthStatus } from '../../types/auth';

interface AccountsState {
  status: AuthStatus | null;
  loading: boolean;
  busy: string | null;
  error: string | null;
  notice: string | null;
  login: AuthBeginResult | null;
}

const INITIAL_STATE: AccountsState = {
  status: null,
  loading: true,
  busy: null,
  error: null,
  notice: null,
  login: null,
};

export function useAccounts() {
  const [state, setState] = useState<AccountsState>(INITIAL_STATE);
  const mounted = useRef(true);
  const sequence = useRef(0);
  const loginActive = useRef(false);

  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
      loginActive.current = false;
    };
  }, []);

  const refresh = useCallback(async (preserveError = false) => {
    const current = ++sequence.current;
    setState((previous) => ({
      ...previous,
      loading: previous.status === null,
      error: preserveError ? previous.error : null,
    }));
    try {
      const status = await fetchAuthStatus();
      if (!mounted.current || current !== sequence.current) {
        return null;
      }
      setState((previous) => ({
        ...previous,
        status,
        loading: false,
        error: preserveError ? previous.error : null,
      }));
      return status;
    } catch (error) {
      if (!mounted.current || current !== sequence.current) {
        return null;
      }
      setState((previous) => ({
        ...previous,
        loading: false,
        error: preserveError && previous.error ? previous.error : describeError(error),
      }));
      return null;
    }
  }, []);

  useEffect(() => {
    void refresh();
  }, [refresh]);

  const applyStatus = useCallback((status: AuthStatus, notice: string | null) => {
    if (!mounted.current) {
      return;
    }
    sequence.current++;
    setState((previous) => ({ ...previous, status, loading: false, notice, error: null }));
  }, []);

  const startLogin = useCallback(async () => {
    if (state.busy) {
      return;
    }
    setState((previous) => ({ ...previous, busy: 'login', error: null, notice: null, login: null }));
    try {
      const result = await beginMicrosoftLogin();
      if (!mounted.current) {
        return;
      }
      loginActive.current = true;
      setState((previous) => ({
        ...previous,
        login: result,
        notice: result.browserOpened
          ? '已打开 Microsoft 官方登录页面，请在该页面完成登录。'
          : '请复制下方官方登录链接，在浏览器中打开并完成登录。',
      }));
    } catch (error) {
      if (!mounted.current) {
        return;
      }
      setState((previous) => ({ ...previous, error: describeError(error) }));
    } finally {
      if (mounted.current) {
        setState((previous) => ({ ...previous, busy: null }));
      }
    }
  }, [state.busy]);

  useEffect(() => {
    if (!state.login) {
      return;
    }
    let disposed = false;
    let timer: number | undefined;
    const poll = async () => {
      if (disposed || !loginActive.current) {
        return;
      }
      try {
        const result = await pollMicrosoftLogin();
        if (disposed || !mounted.current) {
          return;
        }
        if (result.status === 'success') {
          loginActive.current = false;
          setState((previous) => ({ ...previous, login: null, notice: 'Microsoft 账号登录成功并已安全保存。' }));
          await refresh();
          return;
        }
        if (result.status === 'error') {
          loginActive.current = false;
          setState((previous) => ({
            ...previous,
            login: null,
            error: result.error ?? 'Microsoft 登录失败，请重试。',
          }));
          return;
        }
        if (result.status === 'cancelled') {
          loginActive.current = false;
          setState((previous) => ({ ...previous, login: null, notice: '已取消 Microsoft 登录。' }));
          return;
        }
        timer = window.setTimeout(() => void poll(), 800);
      } catch (error) {
        if (!disposed && mounted.current) {
          loginActive.current = false;
          setState((previous) => ({ ...previous, login: null, error: describeError(error) }));
        }
      }
    };
    timer = window.setTimeout(() => void poll(), 800);
    return () => {
      disposed = true;
      if (timer !== undefined) {
        window.clearTimeout(timer);
      }
    };
  }, [state.login, refresh]);

  const cancelLogin = useCallback(async () => {
    loginActive.current = false;
    setState((previous) => ({ ...previous, busy: 'cancel', login: null, error: null }));
    try {
      await cancelMicrosoftLogin();
      if (mounted.current) {
        setState((previous) => ({ ...previous, notice: '已取消 Microsoft 登录。' }));
      }
    } catch (error) {
      if (mounted.current) {
        setState((previous) => ({ ...previous, error: describeError(error) }));
      }
    } finally {
      if (mounted.current) {
        setState((previous) => ({ ...previous, busy: null }));
      }
    }
  }, []);

  const runAccountAction = useCallback(
    async (action: string, task: () => Promise<AuthStatus>, successNotice: string) => {
      if (state.busy) {
        return;
      }
      setState((previous) => ({ ...previous, busy: action, error: null, notice: null }));
      try {
        const status = await task();
        if (mounted.current) {
          applyStatus(status, successNotice);
        }
      } catch (error) {
        if (mounted.current) {
          setState((previous) => ({ ...previous, error: describeError(error) }));
          await refresh(true);
        }
      } finally {
        if (mounted.current) {
          setState((previous) => ({ ...previous, busy: null }));
        }
      }
    },
    [applyStatus, refresh, state.busy],
  );

  const verify = useCallback(
    async (accountId: string) => {
      if (state.busy) {
        return;
      }
      setState((previous) => ({ ...previous, busy: `verify:${accountId}`, error: null, notice: null }));
      try {
        const account = await validateAccount(accountId);
        if (!mounted.current) {
          return;
        }
        sequence.current++;
        setState((previous) => ({
          ...previous,
          status: previous.status
            ? {
                ...previous.status,
                accounts: previous.status.accounts.map((entry) =>
                  entry.id === account.id ? account : entry,
                ),
              }
            : previous.status,
          notice: `会话有效：${account.name}`,
        }));
      } catch (error) {
        if (mounted.current) {
          setState((previous) => ({ ...previous, error: describeError(error) }));
          await refresh(true);
        }
      } finally {
        if (mounted.current) {
          setState((previous) => ({ ...previous, busy: null }));
        }
      }
    },
    [refresh, state.busy],
  );

  const switchTo = useCallback(
    (accountId: string) =>
      runAccountAction(`switch:${accountId}`, () => switchAccount(accountId), '已切换当前 Microsoft 账号。'),
    [runAccountAction],
  );

  const remove = useCallback(
    (accountId: string) =>
      runAccountAction(`remove:${accountId}`, () => removeAccount(accountId), '已从本机移除账号及其安全凭据。'),
    [runAccountAction],
  );

  return { ...state, refresh, startLogin, cancelLogin, verify, switchTo, remove };
}
