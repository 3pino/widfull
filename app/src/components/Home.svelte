<script lang="ts">
  import CircleAlert from '@lucide/svelte/icons/circle-alert';
  import CircleCheck from '@lucide/svelte/icons/circle-check';
  import ExternalLink from '@lucide/svelte/icons/external-link';
  import Eye from '@lucide/svelte/icons/eye';
  import Lock from '@lucide/svelte/icons/lock';
  import SettingChecks from '@3pino/app-kit-web/android/SettingChecks.svelte';
  import type { SettingId } from '@3pino/app-kit-web/android';
  import Button from '@3pino/ui-kit-web/Button.svelte';
  import Loader from '@3pino/ui-kit-web/Loader.svelte';
  import Section from '@3pino/ui-kit-web/Section.svelte';
  import SettingRow from '@3pino/ui-kit-web/SettingRow.svelte';
  import StatusLine from '@3pino/ui-kit-web/StatusLine.svelte';
  import Toggle from '@3pino/ui-kit-web/Toggle.svelte';
  import { openUrl } from '@tauri-apps/plugin-opener';
  import { isAndroid, native } from '../lib/native';
  import { store } from '../lib/store.svelte';
  import { SHIZUKU_SOURCES, SHIZUKU_TEXT } from '../lib/types';
  import { errorText, ui } from '../lib/ui.svelte';
  import Page from '@3pino/ui-kit-web/Page.svelte';

  const status = $derived(store.status);

  // 必要な Android の設定。足りないものは「修正」で、Shizuku を通して付ける（設定画面へは案内しない）
  const PERMISSIONS: { id: SettingId; name: string; minSdk?: number }[] = [
    { id: 'accessibility:dev.widfull.plugin.WidfullAccessibilityService', name: 'ユーザー補助サービス' },
    { id: 'overlay', name: '他のアプリの上に重ねて表示' },
    { id: 'notification_listener:dev.widfull.plugin.WidfullNotificationListener', name: '通知へのアクセス' },
    { id: 'battery', name: '電池の最適化から除外' },
    { id: 'permission:android.permission.CAMERA', name: 'カメラ' },
    // 設定ファイルのコピー（.3pino-works/widfull/）。Android 11 以降
    { id: 'all_files', name: 'すべてのファイルへのアクセス', minSdk: 30 },
  ];
  const permissions = $derived(PERMISSIONS.filter((p) => (status?.sdkInt ?? 0) >= (p.minSdk ?? 0)));
  let allFiles: boolean | undefined;

  async function toggleEnabled(enabled: boolean) {
    try {
      if (!(await store.saveConfig((config) => ({ ...config, enabled })))) return;
      ui.toast(enabled ? 'カスタムロック画面を有効にしました' : 'カスタムロック画面を停止しました');
    } catch (e) {
      ui.toast(errorText(e), 'error');
    }
  }

  async function previewLockscreen() {
    try {
      await native.testLockscreenPreview();
    } catch (e) {
      ui.toast(errorText(e), 'error');
    }
  }
</script>

<Page title="ホーム" header={false}>
  {#if !status}
    <Loader center />
  {:else}
    <Section title="ロック画面">
      <SettingRow
        name="カスタムロック画面"
        description={`${status.deviceModel} (Android ${status.androidRelease})`}
        icon={store.config.enabled ? (status.accessibilityEnabled ? CircleCheck : CircleAlert) : Lock}
        class={store.config.enabled ? (status.accessibilityEnabled ? 'check-ok' : 'check-warn') : ''}
      >
        {#snippet control()}
          <Toggle
            label="カスタムロック画面"
            checked={store.config.enabled}
            disabled={store.saving}
            onchange={toggleEnabled}
          />
        {/snippet}
      </SettingRow>

      <SettingRow name="プレビュー" description="現在の配置を画面で確認します" icon={Eye}>
        {#snippet control()}
          <Button variant="primary" icon={Eye} onclick={previewLockscreen}>プレビュー</Button>
        {/snippet}
      </SettingRow>
    </Section>

    <Section title="設定">
      {#if isAndroid}
        <SettingChecks
          items={permissions}
          notify={(text, kind) => ui.toast(text, kind)}
          onchange={(result) => {
            void store.refreshStatus();
            // 全ファイルへのアクセスが付いたら、設定ファイルのコピーを取り込む
            const ok = result.items.find((item) => item.id === 'all_files')?.ok;
            if (ok && allFiles === false) void store.refreshConfig().catch(() => {});
            allFiles = ok;
          }}
        />
        {#if status.shizukuState === 'not_installed' || status.shizukuState === 'too_old'}
          {#each SHIZUKU_SOURCES as src (src.name)}
            <SettingRow name={src.name} description={src.note || undefined}>
              {#snippet control()}
                <Button icon={ExternalLink} onclick={() => void openUrl(src.url)}>GitHub</Button>
              {/snippet}
            </SettingRow>
          {/each}
        {/if}
      {:else}
        <StatusLine kind="muted">{SHIZUKU_TEXT.unsupported}</StatusLine>
      {/if}
    </Section>
  {/if}
</Page>
