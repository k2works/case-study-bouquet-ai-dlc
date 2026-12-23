// すべての画面で使う、小さな動き。動かなくても、画面の操作はできる。
(() => {
  'use strict';

  const LOADING_AFTER = 1000;

  // ---- 読み込みが 1 秒を超えたら知らせる ----

  const loading = document.getElementById('loading');
  let timer;

  function startLoading() {
    clearTimeout(timer);
    timer = setTimeout(() => {
      loading.hidden = false;
    }, LOADING_AFTER);
  }

  function stopLoading() {
    clearTimeout(timer);
    loading.hidden = true;
  }

  document.addEventListener('click', (event) => {
    const link = event.target.closest('a[href]');
    const opensElsewhere = event.metaKey || event.ctrlKey || event.shiftKey || event.altKey;
    if (!link || opensElsewhere || event.defaultPrevented || link.target) {
      return;
    }
    const to = new URL(link.href);
    const isSamePage = to.pathname === location.pathname && to.search === location.search && to.hash;
    if (!isSamePage) {
      startLoading();
    }
  });
  window.addEventListener('pageshow', stopLoading);

  // ---- 写真が届かないときは、同じ大きさの枠に商品の名称を見せる ----

  const hideMissing = (image) => {
    image.hidden = true;
  };
  for (const image of document.querySelectorAll('.photo-frame img')) {
    if (image.complete && image.naturalWidth === 0 && image.currentSrc) {
      hideMissing(image);
    } else {
      image.addEventListener('error', () => hideMissing(image));
    }
  }

  // ---- 離れるときに、秘密の値を消す。ブラウザが画面を覚えていても、戻って見られないようにする ----

  window.addEventListener('pagehide', () => {
    for (const secret of document.querySelectorAll('[data-forget]')) {
      secret.replaceChildren();
    }
  });

  // ---- 基本情報の切り替え。矢印で移り、Enter で開く ----

  for (const list of document.querySelectorAll('[role="tablist"]')) {
    const tabs = [...list.querySelectorAll('[role="tab"]')];
    for (const tab of tabs) {
      tab.tabIndex = tab.getAttribute('aria-selected') === 'true' ? 0 : -1;
    }
    list.addEventListener('keydown', (event) => {
      const step = { ArrowRight: 1, ArrowLeft: -1 }[event.key];
      const current = tabs.indexOf(document.activeElement);
      if (!step || current < 0) {
        return;
      }
      event.preventDefault();
      tabs[(current + step + tabs.length) % tabs.length].focus();
    });
  }
})();
