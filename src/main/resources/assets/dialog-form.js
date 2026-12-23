// 本数を入れて「確かめる」フォームを、JavaScript が動くときは小窓で開く（NFR11.7）。
// 動かないときは、同じ確かめを 1 つの画面として開く。
(() => {
  'use strict';

  document.addEventListener('submit', (event) => {
    const form = event.target.closest('form[data-dialog-form]');
    if (!form || event.defaultPrevented) {
      return;
    }
    event.preventDefault();
    const query = new URLSearchParams(new FormData(form)).toString();
    const link = document.createElement('a');
    link.hidden = true;
    link.dataset.dialog = '';
    link.href = form.action + (query ? '?' + query : '');
    // 小窓を閉じたとき、押した「廃棄する」のボタンへ戻す。
    link.openerElement = event.submitter ?? form.querySelector('button');
    form.append(link);
    link.click();
    link.remove();
  });
})();
