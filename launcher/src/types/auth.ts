export interface AccountSummary {
  id: string;
  name: string;
  accountType: string;
  active: boolean;
  needsReauth: boolean;
}

export interface AuthStatus {
  configured: boolean;
  pending: boolean;
  accounts: AccountSummary[];
  activeAccountId: string | null;
  setupHint: string | null;
  redirectUri?: string | null;
}

export interface AuthBeginResult {
  authUrl: string;
  browserOpened: boolean;
  expiresInSeconds: number;
  redirectUri: string;
}

export interface AuthPollResult {
  status: 'idle' | 'pending' | 'success' | 'error' | 'cancelled';
  stage: string;
  account: AccountSummary | null;
  error: string | null;
}
