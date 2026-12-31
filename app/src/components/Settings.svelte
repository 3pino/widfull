<script lang="ts">
  import { onMount } from 'svelte';
  import Layers from '@lucide/svelte/icons/layers';
  import SegmentedButton from '@3pino/ui-kit-web/SegmentedButton.svelte';
  import Section from '@3pino/ui-kit-web/Section.svelte';
  import SettingRow from '@3pino/ui-kit-web/SettingRow.svelte';
  import UpdateSettings from '@3pino/app-kit-web/updater/UpdateSettings.svelte';
  import DiagnosticsPage from '@3pino/app-kit-web/diag/DiagnosticsPage.svelte';
  import DiagnosticsRow from '@3pino/app-kit-web/diag/DiagnosticsRow.svelte';
  import ThemePage from '@3pino/app-kit-web/theme/ThemePage.svelte';
  import ThemeRow from '@3pino/app-kit-web/theme/ThemeRow.svelte';
  import { theme } from '../lib/theme';
  import type { Updater } from '@3pino/app-kit-web/updater';
  import { watchSubSlide } from '@3pino/ui-kit-web/slide.svelte';
  import { isAndroid } from '../lib/native';
  import { store } from '../lib/store.svelte';
  import type { OverlayMode } from '../lib/types';
  import { errorText, ui } from '../lib/ui.svelte';
  import Page from '@3pino/ui-kit-web/Page.svelte';

  let { updater }: { updater: Updater } = $props();

  onMount(() => {
    void updater.loadVersion();
  });

  $effect(() => {
    if (!ui.settingsSub) return;
    return ui.pushLayer(() => (ui.settingsSub = null));
  });
  watchSubSlide(() => ui.settingsSub, (sub) => (sub ? 1 : 0));

  function diagContext(): [string, string][] {
    const cfg = store.config;
    const items = cfg.lockscreen.items;
    const entries: [string, string][] = [
      ['プラットフォーム', isAndroid ? 'android' : 'desktop'],
      ['カスタムロック画面', cfg.enabled ? '有効' : '停止'],
      ['表示方式', cfg.overlayMode],
      ['配置項目数', String(items.length)],
      ['対象アプリ数', String(items.filter((it) => it.kind === 'app').length)],
      ['ウィジェット数', String(items.filter((it) => it.kind === 'app_widget').length)],
      ['アクション数', String(items.filter((it) => it.kind === 'action').length)],
    ];
    const st = store.status;
    if (st) {
      entries.push(
        ['ユーザー補助', String(st.accessibilityEnabled)],
        ['ロック画面動作中', String(st.lockscreenActive)],
        ['Shizuku', st.shizukuState],
        ['Pinohub', st.pinohubInstalled ? 'あり' : 'なし'],
      );
    }
    return entries;
  }

  async function setMode(mode: OverlayMode) {
    try {
      if (!(await store.saveConfig((config) => ({ ...config, overlayMode: mode })))) return;
      ui.toast('表示方式を保存しました');
    } catch (e) {
      ui.toast(errorText(e), 'error');
    }
  }
</script>

{#if ui.settingsSub === 'diag'}
  <DiagnosticsPage onback={() => (ui.settingsSub = null)} context={diagContext} notify={(text, kind, action) => ui.toast(text, kind, action)} />
{:else if ui.settingsSub === 'theme'}
  <ThemePage {theme} onback={() => (ui.settingsSub = null)} />
{:else}
<Page title="設定" header={false}>
  <!-- With a registered fingerprint sensor the overlay is always used: the activity cannot take the fingerprint -->
  {#if !(store.config.udfpsCutout.enabled && store.config.udfpsCutout.sensor)}
    <Section title="ロック画面の動作方式">
      <SettingRow
        name="表示方式"
        description="通常は「ユーザー補助オーバーレイ」を推奨。デバイスによって相性が悪い場合は Activity 方式へ切り替えます"
        icon={Layers}
      >
        {#snippet control()}
          <SegmentedButton
            label="表示方式"
            value={store.config.overlayMode}
            options={[
              { value: 'accessibility', label: 'オーバーレイ' },
              { value: 'activity', label: 'Activity' },
            ]}
            onchange={setMode}
          />
        {/snippet}
      </SettingRow>
    </Section>
  {/if}

  <!-- Only with a pinohub which has the themes -->
  {#if theme.state?.available}
    <Section title="外観">
      <ThemeRow {theme} onclick={() => (ui.settingsSub = 'theme')} />
    </Section>
  {/if}

  <Section title="アプリについて">
    <UpdateSettings {updater} appName="Widfull" notify={(text) => ui.toast(text)} />
    <DiagnosticsRow onclick={() => (ui.settingsSub = 'diag')} />
  </Section>
</Page>
{/if}
