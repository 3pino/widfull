<script lang="ts">
  import Button from '@3pino/ui-kit-web/Button.svelte';
  import { holdRepeat } from '../lib/holdRepeat';

  let {
    label,
    value,
    step,
    onset,
  }: {
    label: string;
    value: number;
    step: number;
    /** False when the value is not taken. */
    onset: (value: number) => boolean;
  } = $props();

  function typed(e: Event & { currentTarget: HTMLInputElement }) {
    const input = e.currentTarget;
    onset(Number(input.value));
    // Also when it was not taken, which changes nothing to draw again
    input.value = String(value);
  }
</script>

<div class="stepper">
  <span class="small muted">{label}</span>
  <div class="stepper-controls">
    <Button label="{label}を減らす" disabled={value <= 0} {@attach holdRepeat(() => onset(Math.max(0, value - step)))}>−</Button>
    <input class="stepper-value" inputmode="numeric" aria-label={label} {value} onchange={typed} />
    <Button label="{label}を増やす" {@attach holdRepeat(() => onset(value + step))}>＋</Button>
  </div>
</div>
