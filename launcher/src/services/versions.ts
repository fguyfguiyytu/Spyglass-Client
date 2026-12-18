import { invoke } from '@tauri-apps/api/core';
import type { CreateInstanceRequest, GameInstance, VersionCatalog } from '../types/versions';

export const VERSIONS_COMMANDS = {
  catalog: 'versions_catalog',
  list: 'instances_list',
  create: 'instances_create',
  copy: 'instances_copy',
  delete: 'instances_delete',
} as const;

export function fetchVersionCatalog(): Promise<VersionCatalog> {
  return invoke<VersionCatalog>(VERSIONS_COMMANDS.catalog);
}

export function fetchInstances(): Promise<GameInstance[]> {
  return invoke<GameInstance[]>(VERSIONS_COMMANDS.list);
}

export function createInstance(request: CreateInstanceRequest): Promise<GameInstance> {
  return invoke<GameInstance>(VERSIONS_COMMANDS.create, { request });
}

export function copyInstance(instanceId: string): Promise<GameInstance> {
  return invoke<GameInstance>(VERSIONS_COMMANDS.copy, { instanceId });
}

export function deleteInstance(instanceId: string): Promise<GameInstance[]> {
  return invoke<GameInstance[]>(VERSIONS_COMMANDS.delete, { instanceId });
}
