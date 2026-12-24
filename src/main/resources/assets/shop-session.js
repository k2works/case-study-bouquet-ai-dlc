// ログインが切れる 5 分前の知らせ（得意先）。60 分操作がなければ切れる。
(() => {
  'use strict';

  const WARN_BEFORE = 5 * 60;
  const RETRY_AFTER = 60;

  const warning = document.getElementById('session-warning');
  const message = warning.querySelector('p');
  const button = warning.querySelector('button');
  let timer;

  function checkAfter(seconds) {
    clearTimeout(timer);
    timer = setTimeout(check, Math.max(0, seconds) * 1000);
  }

  // 出す前に残り時間を聞く。この問い合わせでは、期限は延びない。
  async function check() {
    let response;
    try {
      response = await fetch('/shop/session/remaining', { cache: 'no-store' });
    } catch {
      checkAfter(RETRY_AFTER);
      return;
    }
    if (response.status === 401) {
      showEnded();
    } else if (!response.ok) {
      checkAfter(RETRY_AFTER);
    } else {
      const remaining = Number(await response.text());
      warning.hidden = remaining > WARN_BEFORE;
      checkAfter(warning.hidden ? remaining - WARN_BEFORE : remaining);
    }
  }

  function showEnded() {
    const link = document.createElement('a');
    link.href = '/shop/login';
    link.textContent = 'ログインし直す';
    message.textContent = 'ログインが切れました。入力の途中の内容は残っています。';
    button.replaceWith(link);
    warning.hidden = false;
  }

  button.addEventListener('click', async () => {
    const field = document.querySelector('input[name="_csrf"]');
    const csrf = field ? field.value : '';
    try {
      const response = await fetch('/shop/session/extend', { method: 'POST', body: new URLSearchParams({ _csrf: csrf }) });
      if (response.status === 401) {
        showEnded();
        return;
      }
      if (!response.ok) {
        throw new Error(String(response.status));
      }
    } catch {
      message.textContent = '延ばせませんでした。もう一度お試しください。';
      return;
    }
    message.textContent = 'まもなくログインが切れます';
    warning.hidden = true;
    document.getElementById('main').focus({ preventScroll: true });
    checkAfter(Number(warning.dataset.lifetime) - WARN_BEFORE);
  });

  checkAfter(Number(warning.dataset.lifetime) - WARN_BEFORE);
})();
