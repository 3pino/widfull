// 不足している権限（ナビの印）。設定と状態を読めたら監視を始め、必要な設定が変わるたびに確認する
import type { NamedSetting } from '@3pino/app-kit-web/android';
import { startPermissionWatch } from '@3pino/app-kit-web/android/permissionWatch';
import { neededPermissions } from './permissions';
import { store } from './store.svelte';

class PermissionState {
  needed = $derived(neededPermissions(store.config, store.status?.sdkInt ?? 0));
  missing = $state<NamedSetting[]>([]);
  private watch: ReturnType<typeof startPermissionWatch> | undefined;

  /** `onopen`: Pinohub の権限の通知から開かれた。返すのは、止める関数 */
  start(onopen: () => void): () => void {
    this.watch = startPermissionWatch({
      items: () => this.needed,
      onmissing: (missing) => (this.missing = missing),
      onopen,
    });
    return () => {
      this.watch?.stop();
      this.watch = undefined;
    };
  }

  refresh(): void {
    void this.watch?.refresh();
  }
}

export const permissionState = new PermissionState();
