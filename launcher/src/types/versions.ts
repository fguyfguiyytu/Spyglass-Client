export interface GameInstance {
  id: string;
  name: string;
  minecraftVersion: string;
  loader: string;
  loaderVersion: string;
  directory: string;
  createdAt: number;
  installState: 'not_installed' | 'installed' | string;
}

export interface CreateInstanceRequest {
  name: string;
  minecraftVersion: string;
  forgeVersion: string;
}

export interface MinecraftVersion {
  id: string;
  versionType: string;
  releaseTime: string;
}

export interface ForgeVersion {
  minecraftVersion: string;
  forgeVersion: string;
  fullVersion: string;
}

export interface VersionCatalog {
  latestRelease: string;
  latestSnapshot: string;
  minecraftVersions: MinecraftVersion[];
  forgeVersions: ForgeVersion[];
  targetMinecraft: string;
  targetForge: string;
  fetchedAtMs: number;
  warnings: string[];
}
