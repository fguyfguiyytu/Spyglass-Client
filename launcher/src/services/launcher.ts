import { invoke } from '@tauri-apps/api/core';
import type { GameStatus } from '../types/launcher';

export const LAUNCHER_COMMANDS = {
  launch: 'launch_game',
  status: 'game_status',
} as const;

export function launchGame(instanceId?: string): Promise<GameStatus> {
  return invoke<GameStatus>(LAUNCHER_COMMANDS.launch, instanceId ? { instanceId } : {});
}

export function fetchGameStatus(): Promise<GameStatus> {
  return invoke<GameStatus>(LAUNCHER_COMMANDS.status);
}
