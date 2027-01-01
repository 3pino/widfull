import type { Attachment } from 'svelte/attachments';

const DELAY_MS = 450;
const INTERVAL_MS = 90;

/** Runs `step` on a click, and over and over while the button is held. It stops when `step` returns false. */
export const holdRepeat =
  (step: () => boolean): Attachment<HTMLElement> =>
  (button) => {
    let timer: ReturnType<typeof setTimeout> | undefined;
    let repeated = false;
    const stop = () => clearTimeout(timer);
    const again = () => {
      repeated = true;
      if (step()) timer = setTimeout(again, INTERVAL_MS);
    };
    const press = () => {
      stop();
      repeated = false;
      timer = setTimeout(again, DELAY_MS);
    };
    // The click which ends a hold is not one more step
    const click = () => {
      if (!repeated) step();
      repeated = false;
    };
    const menu = (e: Event) => e.preventDefault();
    const ends = ['pointerup', 'pointerleave', 'pointercancel'];

    button.addEventListener('pointerdown', press);
    for (const type of ends) button.addEventListener(type, stop);
    button.addEventListener('click', click);
    button.addEventListener('contextmenu', menu);
    return () => {
      stop();
      button.removeEventListener('pointerdown', press);
      for (const type of ends) button.removeEventListener(type, stop);
      button.removeEventListener('click', click);
      button.removeEventListener('contextmenu', menu);
    };
  };
