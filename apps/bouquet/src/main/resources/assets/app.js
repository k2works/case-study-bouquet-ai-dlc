'use strict';

// どの画面でも使う動き。動かないときも、ふつうの送信と移動で使える

// 失敗を示したときは、そこへ操作の場所を移す
document.querySelector('[data-focus-on-load]')?.focus();

// 送っている間は、押したボタンの文を変えて、押せなくする
document.addEventListener('submit', (event) => {
  const button = event.submitter;
  if (button?.dataset.sending && !('placesOrder' in event.target.dataset)) {
    button.textContent = button.dataset.sending;
    button.disabled = true;
  }
});

// 注文の確定。答えの画面を受け取って入れ替え、10 秒で答えがなければ待つのをやめる
const ORDER_WAIT_MILLIS = 10000;
let confirmingScreen;
let completedScreen;

const showScreen = ({ main, title }) => {
  document.querySelector('main').replaceWith(main);
  document.title = title;
  const heading = main.querySelector('h1');
  heading.tabIndex = -1;
  (main.querySelector('[data-focus-on-load]') ?? heading).focus();
};

const askForOrder = async (form) => {
  const response = await fetch(form.action, {
    method: 'POST',
    body: new URLSearchParams(new FormData(form)),
    signal: AbortSignal.timeout(ORDER_WAIT_MILLIS),
  });
  const answer = new DOMParser().parseFromString(await response.text(), 'text/html');
  const main = answer.querySelector('main');
  // 注文の画面でない故障の答えからは、受注ができたかどうかが分からない
  if (!main || (response.status >= 500 && !('orderScreen' in main.dataset))) {
    throw new Error('結果が分からない');
  }
  return { main, title: answer.title };
};

document.addEventListener('submit', async (event) => {
  const form = event.target;
  if (!('placesOrder' in form.dataset)) {
    return;
  }
  event.preventDefault();
  const button = event.submitter;
  const unknown = form.querySelector('[data-order-unknown]');
  const status = form.querySelector('[data-order-status]');
  const label = button.textContent;
  button.textContent = button.dataset.sending;
  button.disabled = true;
  status.textContent = button.dataset.sending;
  unknown.hidden = true;
  let screen;
  try {
    screen = await askForOrder(form);
  } catch {
    // 受け付けられているかもしれないので、「完了していません」とは示さない
    document.querySelector('[data-testid="save-problem"]')?.remove();
    unknown.hidden = false;
    unknown.focus();
  }
  button.textContent = label;
  button.disabled = false;
  status.textContent = '';
  if (!screen) {
    return;
  }
  if ('orderCompleted' in screen.main.dataset) {
    // 「戻る」で C3 に戻れるようにする。もう一度押しても、同じ受注番号が返る
    confirmingScreen = { main: document.querySelector('main'), title: document.title };
    completedScreen = screen;
    history.pushState({ orderCompleted: true }, '');
  }
  showScreen(screen);
});

window.addEventListener('popstate', (event) => {
  const screen = event.state?.orderCompleted ? completedScreen : confirmingScreen;
  if (screen) {
    showScreen(screen);
  }
});

// 確認の窓を開く。操作の場所は autofocus のボタンに移り、閉じるとブラウザーが元のボタンに戻す
document.addEventListener('click', (event) => {
  const opener = event.target.closest('[data-opens-dialog]');
  if (opener) {
    document.getElementById(opener.dataset.opensDialog).showModal();
  }
  event.target.closest('[data-closes-dialog]')?.closest('dialog').close();
});

// 選ぶと内容が変わる欄。選んだらすぐに開き直す
document.addEventListener('change', (event) => {
  event.target.closest('[data-submits-on-change]')?.requestSubmit();
});

// 行を足す、除く。行のまとまりに data-rows、その中に並び（data-row-list）とひな型（template）を置く
const firstField = (row) => row.querySelector('input, select');

const renumberRows = (rows) => {
  rows.querySelectorAll('[data-row]').forEach((row, index) => {
    row.querySelectorAll('[data-row-number]').forEach((number) => {
      number.textContent = index + 1;
    });
  });
};

document.addEventListener('click', (event) => {
  const rows = event.target.closest('[data-rows]');
  if (event.target.closest('[data-adds-row]')) {
    const row = rows.querySelector('template').content.querySelector('[data-row]').cloneNode(true);
    rows.querySelector('[data-row-list]').append(row);
    renumberRows(rows);
    firstField(row).focus();
  }
  if (event.target.closest('[data-removes-row]')) {
    const row = event.target.closest('[data-row]');
    const next = row.nextElementSibling;
    row.remove();
    renumberRows(rows);
    (next ? firstField(next) : rows.querySelector('[data-adds-row]')).focus();
  }
});

// Tab は、開いた窓の中だけを回る
document.addEventListener('keydown', (event) => {
  const dialog = document.querySelector('dialog[open]');
  if (event.key !== 'Tab' || !dialog) {
    return;
  }
  const controls = [...dialog.querySelectorAll('a[href], button, input, select, textarea')]
    .filter((control) => !control.disabled);
  const [from, to] = event.shiftKey ? [controls[0], controls.at(-1)] : [controls.at(-1), controls[0]];
  if (document.activeElement === from) {
    event.preventDefault();
    to.focus();
  }
});
