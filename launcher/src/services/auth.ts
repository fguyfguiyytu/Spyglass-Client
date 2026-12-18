import { invoke } from '@tauri-apps/api/core';
import type { AccountSummary, AuthBeginResult, AuthPollResult, AuthStatus } from '../types/auth';

export const AUTH_COMMANDS = {
  status: 'auth_status',
  begin: 'auth_begin',
  poll: 'auth_poll',
  cancel: 'auth_cancel',
  validate: 'accounts_validate',
  switch: 'accounts_switch',
  remove: 'accounts_remove',
} as const;

export function fetchAuthStatus(): Promise<AuthStatus> {
  return invoke<AuthStatus>(AUTH_COMMANDS.status);
}

export function beginMicrosoftLogin(): Promise<AuthBeginResult> {
  return invoke<AuthBeginResult>(AUTH_COMMANDS.begin);
}

export function pollMicrosoftLogin(): Promise<AuthPollResult> {
  return invoke<AuthPollResult>(AUTH_COMMANDS.poll);
}

export function cancelMicrosoftLogin(): Promise<void> {
  return invoke<void>(AUTH_COMMANDS.cancel);
}

export function validateAccount(accountId: string): Promise<AccountSummary> {
  return invoke<AccountSummary>(AUTH_COMMANDS.validate, { accountId });
}

export function switchAccount(accountId: string): Promise<AuthStatus> {
  return invoke<AuthStatus>(AUTH_COMMANDS.switch, { accountId });
}

export function removeAccount(accountId: string): Promise<AuthStatus> {
  return invoke<AuthStatus>(AUTH_COMMANDS.remove, { accountId });
}
