<script lang="ts">
  import { onMount } from 'svelte';
  import Layers from '@lucide/svelte/icons/layers';
  import SegmentedButton from '@3pino/ui-kit-web/SegmentedButton.svelte';
  import Section from '@3pino/ui-kit-web/Section.svelte';
  import SettingRow from '@3pino/ui-kit-web/SettingRow.svelte';
  import UpdateSettings from '@3pino/app-kit-web/updater/UpdateSettings.svelte';
  import type { Updater } from '@3pino/app-kit-web/updater';
  import { store } from '../lib/store.svelte';
  import type { OverlayMode } from '../lib/types';
  import { errorText, ui } from '../lib/ui.svelte';
  import Page from '@3pino/ui-kit-web/Page.svelte';

  let { updater }: { updater: Updater } = $props();

  onMount(() => {
    void updater.loadVersion();
  });

  async function setMode(mode: OverlayMode) {
    try {
      if (!(await store.saveConfig((config) => ({ ...config, overlayMode: mode })))) return;
      ui.toast('表示方式を保存しました');
    } catch (e) {
      ui.toast(errorText(e), 'error');
    }
  }
</script>

<Page title="設定" header={false}>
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

  <Section title="このアプリ">
    <UpdateSettings {updater} appName="Widfull" notify={(text) => ui.toast(text)} />
  </Section>
</Page>
