# Spyglass Launcher — Application Information for Mojang AppID Review

## Application overview

- **Application name:** Spyglass Launcher
- **Azure application (client) ID:** `e02c8c22-da11-4800-9b6a-448e1ee5e58d`
- **Platform:** Windows 10 / Windows 11 x64 desktop launcher
- **Technology:** Rust + Tauri 2 + React + TypeScript
- **Game target:** Minecraft Java Edition 1.8.9 with Forge 11.15.1.2318
- **License / commercial status:** free, open source, non-commercial; no ads, no in-app purchases, no telemetry

Spyglass Launcher is an independent, community-built game launcher for Minecraft: Java Edition. It allows a player to sign in with their **own** Microsoft account, install the official Minecraft 1.8.9 + Forge files into an isolated instance directory, and launch the game on Windows.

## How the Microsoft account sign-in is used

1. The launcher opens the system browser with the official Microsoft OAuth 2.0 authorization-code endpoint (`https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize`) using PKCE (S256), a random `state` value and the registered loopback redirect URI `http://localhost:53682`. It never asks for the user's Microsoft password and never displays a password form.
2. After the authorization code is exchanged, the launcher performs Xbox Live (RPS) user authentication.
3. It then requests an XSTS token with relying party `rp://api.minecraftservices.com/`.
4. The XSTS token is used to call the official `authentication/login_with_xbox` endpoint to obtain a Minecraft access token for the signed-in user.
5. The launcher checks Java Edition ownership through the official Minecraft Services entitlement endpoint and reads the user's own Minecraft profile (name, UUID, skin) through `/minecraft/profile`.
6. The profile is displayed in the Accounts page and the authenticated session is used only to launch Minecraft for that same user.

No server-side backend is involved in authentication. The launcher does not pool, sell, share or transfer accounts, and it does not bypass Minecraft ownership or entitlement checks.

## Token storage and data handling

- OAuth access tokens, refresh tokens and Minecraft access tokens are stored only in the local **Windows Credential Manager** on the user's device (per-account entry `SpyglassLauncher/minecraft/<profile-id>`).
- Tokens are never written to plain JSON configuration files, included in logs, returned to the launcher UI or sent to any Spyglass server.
- Non-sensitive account metadata locally stores only the Minecraft profile ID, player name, account type and active-account selection.
- The launcher has no analytics, no telemetry and no advertising.

## Game files, downloads and launch

- Minecraft libraries, assets and client JAR are downloaded only from official Mojang endpoints (`piston-meta.mojang.com`, `launchermeta.mojang.com`, `launcher.mojang.com`, `libraries.minecraft.net`, `resources.download.minecraft.net`); verification uses the official SHA-1 values.
- Forge is downloaded from the official Forge Maven (`maven.minecraftforge.net`) and installed with its official installer.
- No Minecraft or Forge files are bundled with or redistributed by Spyglass Launcher.
- The launcher builds the JVM command from the official version metadata and starts the user's locally installed game. It does not modify gameplay or network protocol behavior.

## Fair-play and compliance scope

- Spyglass Client (the accompanying game mod) contains HUD, visual, rendering, configuration and cosmetic modules that are permitted by server rules.
- It does **not** implement automatic attacking, automatic aiming, Reach or Velocity modification, anti-cheat bypasses, unauthorized remote code execution, or piracy/offline-mode authentication bypass.

## Contact and source information

- Source code and issue tracker: see the repository hosting this document.
- Intended use: user authentication and launching of Minecraft: Java Edition for the user's own account only.
