<script lang="ts">
  import Accessibility from '@lucide/svelte/icons/accessibility';
  import BatteryCharging from '@lucide/svelte/icons/battery-charging';
  import Bell from '@lucide/svelte/icons/bell';
  import Camera from '@lucide/svelte/icons/camera';
  import CircleAlert from '@lucide/svelte/icons/circle-alert';
  import CircleCheck from '@lucide/svelte/icons/circle-check';
  import ExternalLink from '@lucide/svelte/icons/external-link';
  import Eye from '@lucide/svelte/icons/eye';
  import Layers from '@lucide/svelte/icons/layers';
  import Lock from '@lucide/svelte/icons/lock';
  import Terminal from '@lucide/svelte/icons/terminal';
  import Button from '@3pino/ui-kit-web/Button.svelte';
  import Section from '@3pino/ui-kit-web/Section.svelte';
  import SettingRow from '@3pino/ui-kit-web/SettingRow.svelte';
  import StatusLine from '@3pino/ui-kit-web/StatusLine.svelte';
  import Toggle from '@3pino/ui-kit-web/Toggle.svelte';
  import { openUrl } from '@tauri-apps/plugin-opener';
  import { isAndroid, native, type PermissionPage } from '../lib/native';
  import { store } from '../lib/store.svelte';
  import { SHIZUKU_SOURCES, SHIZUKU_TEXT } from '../lib/types';
  import { ui } from '../lib/ui.svelte';
  import Page from '@3pino/ui-kit-web/Page.svelte';

  const status = $derived(store.status);
  const shizukuReady = $derived(status?.shizukuState === 'ready');

  async function toggleEnabled(enabled: boolean) {
    try {
      await store.saveConfig({ ...store.config, enabled });
      ui.toast(enabled ? 'カスタムロック画面を有効にしました' : 'カスタムロック画面を停止しました');
    } catch (e) {
      ui.toast(String(e), 'error');
    }
  }

  async function openPerm(page: PermissionPage) {
    try {
      await native.openPermissionSettings(page);
    } catch (e) {
      ui.toast(String(e), 'error');
    }
  }

  async function requestShizuku() {
    try {
      await native.shizukuRequest();
      await store.refreshStatus();
    } catch (e) {
      ui.toast(String(e), 'error');
    }
  }

  async function openShizuku() {
    try {
      if (!(await native.openShizuku())) {
        ui.toast('Shizuku を開けませんでした', 'error');
      }
    } catch (e) {
      ui.toast(String(e), 'error');
    }
  }

  async function grantViaShizuku() {
    try {
      const res = await native.shizukuGrantPermissions();
      if (res.ok) {
        ui.toast('Shizuku 経由で権限を付与しました');
      } else {
        ui.toast(res.output || '権限の付与に失敗しました', 'error');
      }
      await store.refreshStatus();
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
      <div class="setting-row {shizukuReady ? 'check-ok' : 'check-bad'}">
        <span class="setting-row-icon"><Terminal size={20} /></span>
        <div class="setting-row-info">
          <div class="setting-row-name">Shizuku <span class="pill pill-accent">必須</span></div>
          <div class="setting-row-description small muted">
            {SHIZUKU_TEXT[status.shizukuState]}
          </div>
        </div>
        <div class="setting-row-control row">
          {#if status.shizukuState === 'no_permission'}
            <Button variant="primary" onclick={requestShizuku}>許可を求める</Button>
          {:else if shizukuReady}
            <Button variant="primary" onclick={grantViaShizuku}>権限を自動付与</Button>
          {:else if status.shizukuInstalled}
            <Button onclick={openShizuku}>Shizuku を開く</Button>
          {/if}
        </div>
      </div>

      {#if isAndroid && (status.shizukuState === 'not_installed' || status.shizukuState === 'too_old')}
        {#each SHIZUKU_SOURCES as src (src.name)}
          <SettingRow name={src.name} description={src.note || undefined}>
            {#snippet control()}
              <Button icon={ExternalLink} onclick={() => void openUrl(src.url)}>GitHub</Button>
            {/snippet}
          </SettingRow>
        {/each}
      {/if}

      <div class="setting-row {status.accessibilityEnabled ? 'check-ok' : 'check-bad'}">
        <span class="setting-row-icon">
          {#if status.accessibilityEnabled}
            <CircleCheck size={20} />
          {:else}
            <Accessibility size={20} />
          {/if}
        </span>
        <div class="setting-row-info">
          <div class="setting-row-name">ユーザー補助サービス <span class="pill pill-accent">必須</span></div>
          <div class="setting-row-description small muted">
            ロック画面より前面にカスタム UI を表示します
          </div>
        </div>
        <div class="setting-row-control">
          {#if status.accessibilityEnabled}
            <span class="pill pill-ok">有効</span>
          {:else}
            <Button variant="primary" onclick={() => openPerm('accessibility')}>設定を開く</Button>
          {/if}
        </div>
      </div>

      <SettingRow
        name="他のアプリの上に重ねて表示"
        description="ロック解除後の起動や補助表示に使用します"
        icon={status.overlayPermission ? CircleCheck : Layers}
        class={status.overlayPermission ? 'check-ok' : 'check-warn'}
      >
        {#snippet control()}
          {#if status.overlayPermission}
            <span class="pill pill-ok">許可済み</span>
          {:else}
            <Button onclick={() => openPerm('overlay')}>設定を開く</Button>
          {/if}
        {/snippet}
      </SettingRow>

      <SettingRow
        name="通知へのアクセス"
        description="ロック画面に通知一覧を表示します"
        icon={status.notificationAccess ? CircleCheck : Bell}
        class={status.notificationAccess ? 'check-ok' : 'check-warn'}
      >
        {#snippet control()}
          {#if status.notificationAccess}
            <span class="pill pill-ok">許可済み</span>
          {:else}
            <Button onclick={() => openPerm('notifications')}>設定を開く</Button>
          {/if}
        {/snippet}
      </SettingRow>

      <SettingRow
        name="電池の最適化から除外"
        description="常駐サービスが OS に停止されにくくします"
        icon={status.batteryUnrestricted ? CircleCheck : BatteryCharging}
        class={status.batteryUnrestricted ? 'check-ok' : 'check-warn'}
      >
        {#snippet control()}
          {#if status.batteryUnrestricted}
            <span class="pill pill-ok">除外済み</span>
          {:else}
            <Button onclick={() => openPerm('battery')}>設定を開く</Button>
          {/if}
        {/snippet}
      </SettingRow>

      <SettingRow
        name="カメラ（フラッシュライト制御）"
        description="ロック画面のライトボタンに使用します"
        icon={status.cameraPermission ? CircleCheck : Camera}
        class={status.cameraPermission ? 'check-ok' : ''}
      >
        {#snippet control()}
          {#if status.cameraPermission}
            <span class="pill pill-ok">許可済み</span>
          {:else}
            <Button onclick={() => openPerm('app_info')}>アプリ情報</Button>
          {/if}
        {/snippet}
      </SettingRow>
    </Section>
  {/if}
</Page>
