import { invoke } from '@tauri-apps/api/core';
import { isAndroid as detectAndroid } from '@3pino/app-kit-web/core/platform';
import {
  createDefaultConfig,
  normalizeConfig,
  type ActionId,
  type InstalledApp,
  type ShizukuState,
  type WidfullConfig,
  type WidfullStatus,
} from './types';

export const isAndroid = detectAndroid();

const LOCAL_CONFIG_KEY = 'widfull:preview-config';

const DESKTOP_MOCK_APPS: InstalledApp[] = [
  { label: 'カメラ', packageName: 'com.google.android.GoogleCamera', activityName: '' },
  { label: 'メモ', packageName: 'com.google.android.keep', activityName: '' },
  { label: '設定', packageName: 'com.android.settings', activityName: '' },
];

function readDesktopConfig(): WidfullConfig {
  try {
    const raw = localStorage.getItem(LOCAL_CONFIG_KEY);
    if (!raw) return createDefaultConfig();
    return normalizeConfig(JSON.parse(raw) as Partial<WidfullConfig>);
  } catch {
    return createDefaultConfig();
  }
}

function writeDesktopConfig(cfg: WidfullConfig) {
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
  async status(): Promise<WidfullStatus> {
    if (!isAndroid) {
      return {
        accessibilityEnabled: false,
        overlayPermission: false,
        notificationAccess: false,
        cameraPermission: false,
        batteryUnrestricted: false,
        shizukuState: 'unsupported',
        shizukuInstalled: false,
        pinohubInstalled: false,
        lockscreenActive: false,
        sdkInt: 36,
        deviceModel: 'Desktop Preview',
        androidRelease: '16',
      };
    }
    return invoke<WidfullStatus>('plugin:widfull|status');
  },

  async getConfig(): Promise<WidfullConfig> {
    if (!isAndroid) return readDesktopConfig();
    const res = await invoke<{ json: string }>('plugin:widfull|get_config');
    return normalizeConfig(JSON.parse(res.json) as Partial<WidfullConfig>);
  },

  async setConfig(config: WidfullConfig): Promise<WidfullConfig> {
    const normalized = normalizeConfig(config);
    if (!isAndroid) {
      writeDesktopConfig(normalized);
      return normalized;
    }
    await invoke('plugin:widfull|set_config', { json: JSON.stringify(normalized) });
    return normalized;
  },

  async installedApps(): Promise<InstalledApp[]> {
    if (!isAndroid) return DESKTOP_MOCK_APPS;
    const res = await invoke<{ apps: InstalledApp[] }>('plugin:widfull|installed_apps');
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
    return invoke<BoundWidgetResult>('plugin:widfull|bind_app_widget');
  },

  async removeAppWidget(appWidgetId: number): Promise<void> {
    if (!isAndroid) return;
    await invoke('plugin:widfull|remove_app_widget', { appWidgetId });
  },

  async openPermissionSettings(page: PermissionPage): Promise<void> {
    if (!isAndroid) return;
    await invoke('plugin:widfull|open_permission_settings', { page });
  },

  async shizukuStatus(): Promise<ShizukuState> {
    if (!isAndroid) return 'unsupported';
    const res = await invoke<{ state: ShizukuState }>('plugin:widfull|shizuku_status');
    return res.state;
  },

  async shizukuRequest(): Promise<ShizukuState> {
    if (!isAndroid) return 'unsupported';
    const res = await invoke<{ state: ShizukuState }>('plugin:widfull|shizuku_request');
    return res.state;
  },

  async shizukuGrantPermissions(): Promise<ShizukuExecResult> {
    if (!isAndroid) {
      return { ok: false, exitCode: 1, output: 'デスクトッププレビューでは実行できません' };
    }
    return invoke<ShizukuExecResult>('plugin:widfull|shizuku_grant_permissions');
  },

  async openShizuku(): Promise<boolean> {
    if (!isAndroid) return false;
    const res = await invoke<{ opened: boolean }>('plugin:widfull|open_shizuku');
    return res.opened;
  },

  async testLockscreenPreview(): Promise<void> {
    if (!isAndroid) return;
    await invoke('plugin:widfull|test_lockscreen_preview');
  },

  async runAction(actionId: ActionId, shellCommand = ''): Promise<ShizukuExecResult> {
    if (!isAndroid) {
      return { ok: true, exitCode: 0, output: `preview:${actionId}` };
    }
    return invoke<ShizukuExecResult>('plugin:widfull|run_action', { actionId, shellCommand });
  },
};
