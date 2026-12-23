// 戻しにくい操作の前の確かめを、今の画面の上に小窓で示す（NFR11.3）。
// 動かないときや読めないときは、同じ確かめを 1 つの画面として開く。
(() => {
  'use strict';

  const dialog = document.createElement('dialog');
  dialog.className = 'dialog';
  dialog.setAttribute('aria-labelledby', 'confirmation-heading');
  dialog.setAttribute('aria-describedby', 'confirmation-facts');

  let opener;
  let isLoading = false;

  // 確かめの内容は、開くたびに読み直す。先に変わっていたときの断り（409）も、同じ形で届く。
  async function read(link) {
    try {
      const response = await fetch(link.href, { cache: 'no-store' });
      const page = new DOMParser().parseFromString(await response.text(), 'text/html');
      return page.getElementById('confirmation');
    } catch {
      return null;
    }
  }

  async function open(link) {
    if (isLoading) {
      return;
    }
    isLoading = true;
    link.setAttribute('aria-busy', 'true');
    const content = await read(link);
    link.removeAttribute('aria-busy');
    isLoading = false;
    if (!content) {
      // ログインが切れたときや、対象がなくなったときは、その画面へ進む。
      location.assign(link.href);
      return;
    }
    dialog.replaceChildren(document.adoptNode(content));
    if (!dialog.open) {
      // フォームから開いたときは、フォームのボタンへ戻す。
      opener = link.openerElement ?? link;
      document.body.append(dialog);
      dialog.showModal();
    }
    dialog.querySelector('[data-cancel]').focus();
  }

  document.addEventListener('click', (event) => {
    const opensElsewhere = event.metaKey || event.ctrlKey || event.shiftKey || event.altKey;
    const link = event.target.closest('a[data-dialog], dialog a[data-cancel]');
    if (!link || opensElsewhere) {
      return;
    }
    if (link.dataset.cancel !== undefined) {
      event.preventDefault();
      close();
    } else if (dialog.contains(link) || !document.querySelector('main #confirmation')) {
      // 確かめを 1 つの画面で開いているときは、読み直しも画面のまま行う。
      event.preventDefault();
      open(link);
    }
  });

  const isSent = () => dialog.querySelector('form')?.dataset.sent !== undefined;

  function close() {
    if (!isSent()) {
      dialog.close();
    }
  }

  // 実行を送った後は、結果の画面を待つ。
  dialog.addEventListener('cancel', (event) => {
    if (isSent()) {
      event.preventDefault();
    }
  });
  dialog.addEventListener('close', () => {
    dialog.remove();
    dialog.replaceChildren();
    opener.focus();
  });
})();
