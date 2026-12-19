'use strict';

// S4 在庫と入荷予定だけで使う動き。全画面で使う動きは app.js に置く

// 欄で Enter を押したら、その欄がある枠だけを保存する
document.addEventListener('keydown', (event) => {
  const pane = event.target.closest('[data-input-pane]');
  if (event.key === 'Enter' && !event.isComposing && pane && event.target.matches('input')) {
    event.preventDefault();
    pane.querySelector('[data-enter-presses]').click();
  }
});
