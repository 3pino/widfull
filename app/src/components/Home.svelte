<script lang="ts">
  import Accessibility from '@lucide/svelte/icons/accessibility';
  import BatteryCharging from '@lucide/svelte/icons/battery-charging';
  import Bell from '@lucide/svelte/icons/bell';
  import Camera from '@lucide/svelte/icons/camera';
  import Eye from '@lucide/svelte/icons/eye';
  import Layers from '@lucide/svelte/icons/layers';
  import Lock from '@lucide/svelte/icons/lock';
  import RefreshCw from '@lucide/svelte/icons/refresh-cw';
  import ShieldCheck from '@lucide/svelte/icons/shield-check';
  import Terminal from '@lucide/svelte/icons/terminal';
  import Button from '@3pino/ui-kit-web/Button.svelte';
  import Section from '@3pino/ui-kit-web/Section.svelte';
  import SettingRow from '@3pino/ui-kit-web/SettingRow.svelte';
  import Toggle from '@3pino/ui-kit-web/Toggle.svelte';
  import { isAndroid, native, type PermissionPage } from '../lib/native';
  import { store } from '../lib/store.svelte';
  import { ui } from '../lib/ui.svelte';
  import Page from './Page.svelte';

  const status = $derived(store.status);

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
  <div class="card">
    <div class="row row-wrap">
      <div class="grow">
        <div class="row">
          <Lock size={18} />
          <strong>fullwid ロック画面</strong>
        </div>
        <p class="small muted">
          {#if status}
            {status.deviceModel} (Android {status.androidRelease})
          {:else}
            状態を読み込み中…
          {/if}
        </p>
      </div>
      <div class="row">
        <Button icon={RefreshCw} label="更新" onclick={() => void store.refreshStatus()} />
        <Button variant="primary" icon={Eye} onclick={previewLockscreen}>プレビュー</Button>
      </div>
    </div>

    <SettingRow
      name="ロック画面のカスタムを有効にする"
      description="オンにすると、画面消灯・点灯時に設定したロック画面を重ねて表示します"
      icon={Layers}
    >
      {#snippet control()}
        <Toggle
          label="ロック画面のカスタムを有効にする"
          checked={store.config.enabled}
          disabled={store.saving}
          onchange={toggleEnabled}
        />
      {/snippet}
    </SettingRow>
  </div>

  <Section title="権限と連携">
    <SettingRow
      name="ユーザー補助サービス"
      description="ロック画面より前面にカスタム UI を重ねるために必要です"
      icon={Accessibility}
      class={status?.accessibilityEnabled ? 'check-ok' : 'check-bad'}
    >
      {#snippet control()}
        {#if status?.accessibilityEnabled}
          <span class="pill pill-ok">有効</span>
        {:else}
          <Button variant="primary" onclick={() => openPerm('accessibility')}>設定を開く</Button>
        {/if}
      {/snippet}
    </SettingRow>

    <SettingRow
      name="他のアプリの上に重ねて表示"
      description="認証画面やフォールバック表示の起動に必要です"
      icon={Layers}
      class={status?.overlayPermission ? 'check-ok' : 'check-warn'}
    >
      {#snippet control()}
        {#if status?.overlayPermission}
          <span class="pill pill-ok">許可済み</span>
        {:else}
          <Button onclick={() => openPerm('overlay')}>設定を開く</Button>
        {/if}
      {/snippet}
    </SettingRow>

    <SettingRow
      name="通知へのアクセス"
      description="ロック画面やカスタムパネルに通知一覧を表示するために必要です"
      icon={Bell}
      class={status?.notificationAccess ? 'check-ok' : 'check-warn'}
    >
      {#snippet control()}
        {#if status?.notificationAccess}
          <span class="pill pill-ok">許可済み</span>
        {:else}
          <Button onclick={() => openPerm('notifications')}>設定を開く</Button>
        {/if}
      {/snippet}
    </SettingRow>

    <SettingRow
      name="電池の最適化から除外"
      description="常駐が OS に止められにくくします"
      icon={BatteryCharging}
      class={status?.batteryUnrestricted ? 'check-ok' : 'check-warn'}
    >
      {#snippet control()}
        {#if status?.batteryUnrestricted}
          <span class="pill pill-ok">除外済み</span>
        {:else}
          <Button onclick={() => openPerm('battery')}>設定を開く</Button>
        {/if}
      {/snippet}
    </SettingRow>

    <SettingRow
      name="カメラ（フラッシュライト制御）"
      description="ロック画面のライトボタンからフラッシュを制御するために使います"
      icon={Camera}
      class={status?.cameraPermission ? 'check-ok' : 'check-muted'}
    >
      {#snippet control()}
        {#if status?.cameraPermission}
          <span class="pill pill-ok">許可済み</span>
        {:else}
          <Button onclick={() => openPerm('app_info')}>アプリ情報</Button>
        {/if}
      {/snippet}
    </SettingRow>

    <SettingRow
      name="Shizuku 連携"
      description="設定変更や権限の自動付与を ADB 相当の権限で実行します"
      icon={Terminal}
      class={status?.shizukuState === 'ready' ? 'check-ok' : 'check-warn'}
    >
      {#snippet control()}
        {#if status?.shizukuState === 'ready'}
          <Button variant="primary" onclick={grantViaShizuku}>権限を自動付与</Button>
        {:else}
          <Button onclick={() => ui.selectTab('shizuku')}>確認する</Button>
        {/if}
      {/snippet}
    </SettingRow>

    <SettingRow
      name="pinohub 連携"
      description="アプリのインストール・更新や Shizuku 環境を管理するスーパーアプリ"
      icon={ShieldCheck}
    >
      {#snippet control()}
        {#if status?.pinohubInstalled}
          <span class="pill pill-ok">検出済み</span>
        {:else if !isAndroid}
          <span class="pill pill-muted">プレビュー</span>
        {:else}
          <span class="pill pill-muted">未検出</span>
        {/if}
      {/snippet}
    </SettingRow>
  </Section>

  <Section title="開発ロードマップ">
    <div class="card">
      <div class="row">
        <span class="pill pill-accent">Phase 1</span>
        <span>ロック画面カスタム（配置エディタ・解除なしアクション・要解除アプリ起動・ウィジェット）</span>
      </div>
      <div class="row">
        <span class="pill pill-muted">Phase 2</span>
        <span>通知画面・クイック設定の自前パネル化</span>
      </div>
      <div class="row">
        <span class="pill pill-muted">Phase 3</span>
        <span>ランチャー（ホーム画面・共通ウィジェット基盤）</span>
      </div>
    </div>
  </Section>
</Page>
