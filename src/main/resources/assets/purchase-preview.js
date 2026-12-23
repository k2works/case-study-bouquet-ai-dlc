// 発注の画面で、入力が止まって 0.4 秒たったら、余りと廃棄の見込みを 1 回だけ読み直す（NFR1.18）。
// 先に出した問い合わせの答えが遅れて届いても、最新の答えだけを使う。JavaScript が動かなくても、記録はできる。
(() => {
  'use strict';

  const form = document.querySelector('form[data-preview]');
  if (!form) {
    return;
  }
  const DELAY_MS = 400;
  let timer;
  let latest = 0;

  // form.elements.item は、集まりの item() という関数に当たるため、名前で引く。
  const valueOf = (name) => form.elements.namedItem(name).value;

  async function refresh() {
    const sequence = ++latest;
    const query = new URLSearchParams({
      item: valueOf('item'),
      required: valueOf('required'),
      ordered: valueOf('ordered'),
      date: valueOf('date'),
    });
    try {
      const response = await fetch('/purchases/preview?' + query, { cache: 'no-store' });
      const page = new DOMParser().parseFromString(await response.text(), 'text/html');
      const fresh = page.getElementById('preview');
      if (sequence === latest && fresh) {
        document.getElementById('preview').replaceWith(document.adoptNode(fresh));
      }
    } catch {
      // 読めなかったときは、今の表示のまま。記録は止めない。
    }
  }

  form.addEventListener('input', () => {
    clearTimeout(timer);
    timer = setTimeout(refresh, DELAY_MS);
  });
  form.elements.namedItem('item').addEventListener('change', () => {
    clearTimeout(timer);
    timer = setTimeout(refresh, DELAY_MS);
  });
})();
