import { invoke } from '@tauri-apps/api/core';
import { isAndroid as detectAndroid } from '@3pino/app-kit-web/core/platform';
import {
  createDefaultConfig,
  normalizeConfig,
  type ActionId,
  type FullwidConfig,
  type FullwidStatus,
  type InstalledApp,
  type ShizukuState,
} from './types';

export const isAndroid = detectAndroid();

const LOCAL_CONFIG_KEY = 'fullwid:preview-config';

const DESKTOP_MOCK_APPS: InstalledApp[] = [
  { label: 'カメラ', packageName: 'com.google.android.GoogleCamera', activityName: '' },
  { label: 'メモ', packageName: 'com.google.android.keep', activityName: '' },
  { label: '設定', packageName: 'com.android.settings', activityName: '' },
];

function readDesktopConfig(): FullwidConfig {
  try {
    const raw = localStorage.getItem(LOCAL_CONFIG_KEY);
    if (!raw) return createDefaultConfig();
    return normalizeConfig(JSON.parse(raw) as Partial<FullwidConfig>);
  } catch {
    return createDefaultConfig();
  }
}

function writeDesktopConfig(cfg: FullwidConfig) {
  try {
    localStorage.setItem(LOCAL_CONFIG_KEY, JSON.stringify(cfg));
  } catch {
    // Ignore storage quota errors in preview mode.
  }
}

export type PermissionPage = 'accessibility' | 'overlay' | 'notifications' | 'battery' | 'app_info';

export interface BoundWidgetResult {
  cancelled: boolean;
  appWidgetId?: number;
  provider?: string;
}

export interface ShizukuExecResult {
  ok: boolean;
  exitCode: number;
  output: string;
}

export const native = {
  async status(): Promise<FullwidStatus> {
    if (!isAndroid) {
      return {
        accessibilityEnabled: false,
        overlayPermission: false,
        notificationAccess: false,
        cameraPermission: false,
        batteryUnrestricted: false,
        shizukuState: 'unsupported',
        pinohubInstalled: false,
        lockscreenActive: false,
        sdkInt: 36,
        deviceModel: 'Desktop Preview',
        androidRelease: '16',
      };
    }
    return invoke<FullwidStatus>('plugin:fullwid|status');
  },

  async getConfig(): Promise<FullwidConfig> {
    if (!isAndroid) return readDesktopConfig();
    const res = await invoke<{ json: string }>('plugin:fullwid|get_config');
    return normalizeConfig(JSON.parse(res.json) as Partial<FullwidConfig>);
  },

  async setConfig(config: FullwidConfig): Promise<FullwidConfig> {
    const normalized = normalizeConfig(config);
    if (!isAndroid) {
      writeDesktopConfig(normalized);
      return normalized;
    }
    await invoke('plugin:fullwid|set_config', { json: JSON.stringify(normalized) });
    return normalized;
  },

  async installedApps(): Promise<InstalledApp[]> {
    if (!isAndroid) return DESKTOP_MOCK_APPS;
    const res = await invoke<{ apps: InstalledApp[] }>('plugin:fullwid|installed_apps');
    return res.apps;
  },

  async bindAppWidget(): Promise<BoundWidgetResult> {
    if (!isAndroid) {
      return {
        cancelled: false,
        appWidgetId: Math.floor(Math.random() * 9000) + 1000,
        provider: 'Preview Widget',
      };
    }
    return invoke<BoundWidgetResult>('plugin:fullwid|bind_app_widget');
  },

  async removeAppWidget(appWidgetId: number): Promise<void> {
    if (!isAndroid) return;
    await invoke('plugin:fullwid|remove_app_widget', { appWidgetId });
  },

  async openPermissionSettings(page: PermissionPage): Promise<void> {
    if (!isAndroid) return;
    await invoke('plugin:fullwid|open_permission_settings', { page });
  },

  async shizukuStatus(): Promise<ShizukuState> {
    if (!isAndroid) return 'unsupported';
    const res = await invoke<{ state: ShizukuState }>('plugin:fullwid|shizuku_status');
    return res.state;
  },

  async shizukuRequest(): Promise<ShizukuState> {
    if (!isAndroid) return 'unsupported';
    const res = await invoke<{ state: ShizukuState }>('plugin:fullwid|shizuku_request');
    return res.state;
  },

  async shizukuGrantPermissions(): Promise<ShizukuExecResult> {
    if (!isAndroid) {
      return { ok: false, exitCode: 1, output: 'デスクトッププレビューでは実行できません' };
    }
    return invoke<ShizukuExecResult>('plugin:fullwid|shizuku_grant_permissions');
  },

  async testLockscreenPreview(): Promise<void> {
    if (!isAndroid) return;
    await invoke('plugin:fullwid|test_lockscreen_preview');
  },

  async runAction(actionId: ActionId, shellCommand = ''): Promise<ShizukuExecResult> {
    if (!isAndroid) {
      return { ok: true, exitCode: 0, output: `preview:${actionId}` };
    }
    return invoke<ShizukuExecResult>('plugin:fullwid|run_action', { actionId, shellCommand });
  },
};
