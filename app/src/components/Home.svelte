<script lang="ts">
  import CircleAlert from '@lucide/svelte/icons/circle-alert';
  import CircleCheck from '@lucide/svelte/icons/circle-check';
  import ExternalLink from '@lucide/svelte/icons/external-link';
  import Eye from '@lucide/svelte/icons/eye';
  import Lock from '@lucide/svelte/icons/lock';
  import SettingChecks from '@3pino/app-kit-web/android/SettingChecks.svelte';
  import type { SettingId } from '@3pino/app-kit-web/android';
  import Button from '@3pino/ui-kit-web/Button.svelte';
  import Section from '@3pino/ui-kit-web/Section.svelte';
  import SettingRow from '@3pino/ui-kit-web/SettingRow.svelte';
  import StatusLine from '@3pino/ui-kit-web/StatusLine.svelte';
  import Toggle from '@3pino/ui-kit-web/Toggle.svelte';
  import { openUrl } from '@tauri-apps/plugin-opener';
  import { isAndroid, native } from '../lib/native';
  import { store } from '../lib/store.svelte';
  import { SHIZUKU_SOURCES, SHIZUKU_TEXT } from '../lib/types';
  import { ui } from '../lib/ui.svelte';
  import Page from '@3pino/ui-kit-web/Page.svelte';

  const status = $derived(store.status);

  // 必要な Android の設定。足りないものは「直す」で、Shizuku を通して付ける（設定画面へは案内しない）
  const PERMISSIONS: { id: SettingId; name: string; description: string }[] = [
    {
      id: 'accessibility:dev.widfull.plugin.WidfullAccessibilityService',
      name: 'ユーザー補助サービス（必須）',
      description: 'ロック画面より前面にカスタム UI を表示します',
    },
    { id: 'overlay', name: '他のアプリの上に重ねて表示', description: 'ロック解除後の起動や補助表示に使用します' },
    {
      id: 'notification_listener:dev.widfull.plugin.WidfullNotificationListener',
      name: '通知へのアクセス',
      description: 'ロック画面に通知一覧を表示します',
    },
    { id: 'battery', name: '電池の最適化から除外', description: '常駐サービスが OS に停止されにくくします' },
    {
      id: 'permission:android.permission.CAMERA',
      name: 'カメラ（フラッシュライト制御）',
      description: 'ロック画面のライトボタンに使用します',
    },
  ];

  async function toggleEnabled(enabled: boolean) {
    try {
      await store.saveConfig({ ...store.config, enabled });
      ui.toast(enabled ? 'カスタムロック画面を有効にしました' : 'カスタムロック画面を停止しました');
    } catch (e) {
      ui.toast(String(e), 'error');
    }
  }

  async function previewLockscreen() {
    try {
      await native.testLockscreenPreview();
    } catch (e) {
      ui.toast(String(e), 'error');
    }
  }
</script>

<Page title="ホーム" header={false}>
  {#if !status}
    <StatusLine busy>読み込み中</StatusLine>
  {:else}
    <Section title="ロック画面">
      <SettingRow
        name="カスタムロック画面"
        description={`${status.deviceModel} (Android ${status.androidRelease})`}
        icon={store.config.enabled ? (status.accessibilityEnabled ? CircleCheck : CircleAlert) : Lock}
        class={store.config.enabled ? (status.accessibilityEnabled ? 'service-ok' : 'check-warn') : ''}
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

    <Section title="権限">
      {#if isAndroid}
        <SettingChecks
          items={PERMISSIONS}
          notify={(text, kind) => ui.toast(text, kind)}
          onchange={() => void store.refreshStatus()}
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
