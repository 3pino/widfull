// 使っている機能に必要な Android の設定。ナビの印・ホームの「Android の権限」・Pinohub の通知が、この一覧を使う
import type { NamedSetting } from '@3pino/app-kit-web/android';
import type { ActionId, WidfullConfig } from './types';

const ACCESSIBILITY: NamedSetting = {
  id: 'accessibility:dev.widfull.plugin.WidfullAccessibilityService',
  name: 'ユーザー補助サービス',
};
const OVERLAY: NamedSetting = { id: 'overlay', name: '他のアプリの上に重ねて表示' };
const NOTIFICATION_LISTENER: NamedSetting = {
  id: 'notification_listener:dev.widfull.plugin.WidfullNotificationListener',
  name: '通知へのアクセス',
};
const BATTERY: NamedSetting = { id: 'battery', name: '電池の最適化から除外' };
const CAMERA: NamedSetting = { id: 'permission:android.permission.CAMERA', name: 'カメラ' };
const DND: NamedSetting = { id: 'notification_policy', name: 'サイレントモードへのアクセス' };
const SHIZUKU: NamedSetting = { id: 'shizuku', name: 'Shizuku の許可' };
// 設定ファイルのコピー（.3pino-works/widfull/）。Android 11 以降
const ALL_FILES: NamedSetting = { id: 'all_files', name: 'すべてのファイルへのアクセス' };

const DND_ACTIONS: ActionId[] = ['dnd', 'ringer'];
const SHIZUKU_ACTIONS: ActionId[] = ['wifi', 'bluetooth', 'shizuku_cmd'];

/** カスタムロック画面がオフの間は、設定ファイルのコピーの分だけ */
export function neededPermissions(config: WidfullConfig, sdk: number): NamedSetting[] {
  const items = config.enabled ? config.lockscreen.items : [];
  const actions = items.flatMap((item) => (item.kind === 'action' && item.actionId ? [item.actionId] : []));
  const has = (kind: string) => items.some((item) => item.kind === kind);
  const uses = (ids: ActionId[]) => actions.some((id) => ids.includes(id));
  return [
    ...(config.enabled ? [ACCESSIBILITY, OVERLAY] : []),
    ...(has('notifications') ? [NOTIFICATION_LISTENER] : []),
    ...(config.enabled ? [BATTERY] : []),
    ...(has('camera') || uses(['flashlight']) ? [CAMERA] : []),
    ...(uses(DND_ACTIONS) ? [DND] : []),
    ...(uses(SHIZUKU_ACTIONS) ? [SHIZUKU] : []),
    ...(sdk >= 30 ? [ALL_FILES] : []),
  ];
}
