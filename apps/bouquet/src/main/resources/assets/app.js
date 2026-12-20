'use strict';

// どの画面でも使う動き。動かないときも、ふつうの送信と移動で使える

// 失敗を示したときは、そこへ操作の場所を移す
document.querySelector('[data-focus-on-load]')?.focus();

// 送っている間は、押したボタンの文を変えて、押せなくする
document.addEventListener('submit', (event) => {
  const button = event.submitter;
  if (button?.dataset.sending && !('replacesScreen' in event.target.dataset)) {
    button.textContent = button.dataset.sending;
    button.disabled = true;
  }
});

// 送って画面を入れ替える（form に data-replaces-screen）。答えの画面を受け取って入れ替え、10 秒で答えがなければ待つのをやめる。
// form の中に、結果が分からないときの知らせ（data-answer-unknown）と、送っている間の読み上げ（data-sending-status）を置き、
// 答えになる画面の main には data-answer-screen を、「戻る」で前の画面に戻すものには data-adds-history も付ける。
// 入力を失わせたくない form には data-keeps-input を付け、断られた理由を示すところ（data-answer-refused）を置く。
// 送っている間は、入力の枠（data-input-pane）を操作できなくする。
// form の中の窓（dialog）から送るときは、3 つの知らせを窓の中にも置く。入れ替えたあとに、screenshown を知らせる
const ANSWER_WAIT_MILLIS = 10000;
let previousScreen;
let nextScreen;

const showScreen = ({ main, title }) => {
  document.querySelector('main').replaceWith(main);
  document.title = title;
  const heading = main.querySelector('h1');
  heading.tabIndex = -1;
  (main.querySelector('[data-focus-on-load]') ?? heading).focus();
  document.dispatchEvent(new Event('screenshown'));
};

const askForScreen = async (address, fields) => {
  const response = await fetch(address, {
    method: 'POST',
    body: new URLSearchParams(fields),
    signal: AbortSignal.timeout(ANSWER_WAIT_MILLIS),
  });
  const answer = new DOMParser().parseFromString(await response.text(), 'text/html');
  const main = answer.querySelector('main');
  // 答えになる画面でない故障からは、保存されたかどうかが分からない
  if (!main || (response.status >= 500 && !('answerScreen' in main.dataset))) {
    throw new Error('結果が分からない');
  }
  return { main, title: answer.title, movedTo: response.redirected ? response.url : undefined };
};

const lockPanes = (form, locked) => {
  form.querySelectorAll('[data-input-pane]').forEach((pane) => {
    pane.inert = locked;
  });
};

// 答えが入力の画面でなければ、画面を入れ替えずに、ほかの画面へ移るか、断られた理由だけを示す
const keepsInput = (form, notices, screen) => {
  if (!('keepsInput' in form.dataset) || 'answerScreen' in screen.main.dataset) {
    return false;
  }
  if (screen.movedTo) {
    leaveTo(() => location.assign(screen.movedTo));
    return true;
  }
  const refused = notices.querySelector('[data-answer-refused]');
  refused.textContent = (screen.main.querySelector('.notice') ?? screen.main).textContent.trim();
  refused.hidden = false;
  refused.focus();
  return true;
};

document.addEventListener('submit', async (event) => {
  const form = event.target;
  if (!('replacesScreen' in form.dataset)) {
    return;
  }
  event.preventDefault();
  const button = event.submitter;
  const notices = button.closest('dialog') ?? form;
  const unknown = notices.querySelector('[data-answer-unknown]');
  const status = notices.querySelector('[data-sending-status]');
  const label = button.textContent;
  button.textContent = button.dataset.sending;
  button.disabled = true;
  status.textContent = button.dataset.sending;
  form.querySelectorAll('[data-answer-unknown], [data-answer-refused]').forEach((notice) => {
    notice.hidden = true;
  });
  lockPanes(form, true);
  let screen;
  try {
    const address = button.hasAttribute('formaction') ? button.formAction : form.action;
    screen = await askForScreen(address, new FormData(form));
  } catch {
    // 受け付けられているかもしれないので、「完了していません」とは示さない
    document.querySelector('[data-testid="save-problem"]')?.remove();
    unknown.hidden = false;
    unknown.focus();
  }
  button.textContent = label;
  button.disabled = false;
  status.textContent = '';
  lockPanes(form, false);
  if (!screen || keepsInput(form, notices, screen)) {
    return;
  }
  if ('addsHistory' in screen.main.dataset) {
    previousScreen = { main: document.querySelector('main'), title: document.title };
    nextScreen = screen;
    history.pushState({ nextScreen: true }, '');
  }
  showScreen(screen);
});

window.addEventListener('popstate', (event) => {
  const screen = event.state?.nextScreen ? nextScreen : previousScreen;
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

// 窓の中から送っている間は、Esc で閉じさせない
document.addEventListener('cancel', (event) => {
  if (event.target.querySelector('[data-input-pane]')?.inert) {
    event.preventDefault();
  }
}, { capture: true });

// 保存していない入力があれば、ほかの画面へ移る前に確かめる。main の data-confirms-leaving に、確認の窓の id を書く。
// 入力の枠（data-input-pane）の中で、今の値（data-input-value）と開いたときの値（data-opened-value）を、並んだ順に比べる。
// data-always-unsaved を付けた枠は、値が同じでも、保存していないとみなす
let leaving = false;
let heldMove;

const leaveTo = (move) => {
  leaving = true;
  move();
};

const isPaneUnsaved = (pane) => {
  const values = (selector) =>
    JSON.stringify([...pane.querySelectorAll(selector)].map((field) => field.value));
  return 'alwaysUnsaved' in pane.dataset
    || values('[data-input-value]') !== values('[data-opened-value]');
};

const isUnsaved = () => [...document.querySelectorAll('[data-input-pane]')].some(isPaneUnsaved);

// 移るのを止めて確かめたら true。stay は、残ると決めたときにすること
const holdsMove = (event, move, stay) => {
  const dialog = document.getElementById(document.querySelector('main')?.dataset.confirmsLeaving);
  if (leaving || !dialog || !isUnsaved()) {
    return;
  }
  event.preventDefault();
  event.stopPropagation();
  heldMove = move;
  dialog.addEventListener('close', () => {
    if (!leaving) {
      stay();
    }
  }, { once: true });
  dialog.showModal();
};

document.addEventListener('click', (event) => {
  const link = event.target.closest('a[href]');
  const opensElsewhere = event.ctrlKey || event.metaKey || event.shiftKey;
  if (link && !opensElsewhere && !link.getAttribute('href').startsWith('#')) {
    holdsMove(event, () => location.assign(link.href), () => {});
  }
}, { capture: true });

document.addEventListener('submit', (event) => {
  const form = event.target;
  if (!('replacesScreen' in form.dataset)) {
    holdsMove(event, () => form.requestSubmit(event.submitter), () => form.reset());
  }
}, { capture: true });

document.addEventListener('click', (event) => {
  if (event.target.closest('[data-leaves-screen]')) {
    event.target.closest('dialog').close();
    leaveTo(heldMove);
  }
});

// 閉じるときと、読み直すときは、ブラウザーの決まった確認を出す
window.addEventListener('beforeunload', (event) => {
  if (!leaving && isUnsaved()) {
    event.preventDefault();
  }
});

// 「戻る」で戻ってきたら、もう一度確かめる
window.addEventListener('pageshow', () => {
  leaving = false;
});

// 選ぶと内容が変わる欄。選んだらすぐに開き直す
document.addEventListener('change', (event) => {
  event.target.closest('[data-submits-on-change]')?.requestSubmit();
});

// 行を足す、除く。行のまとまりに data-rows、その中に並び（data-row-list）とひな型（template）を置く。
// 行が 1 つもないときだけ見せる文があれば、data-no-rows を付ける
const firstField = (row) => row.querySelector('input:not([type="hidden"]), select, button');

const renumberRows = (rows) => {
  const list = rows.querySelectorAll('[data-row]');
  list.forEach((row, index) => {
    row.querySelectorAll('[data-row-number]').forEach((number) => {
      number.textContent = index + 1;
    });
  });
  rows.querySelectorAll('[data-no-rows]').forEach((text) => {
    text.hidden = list.length > 0;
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

// Tab は、開いた窓の中だけを回る。窓が重なっていれば、後に書かれた窓を使う。
// 日付の欄は、欄の中でも年、月、日を Tab で移るので、ブラウザーに任せる
document.addEventListener('keydown', (event) => {
  const dialog = [...document.querySelectorAll('dialog[open]')].at(-1);
  if (event.key !== 'Tab' || !dialog) {
    return;
  }
  const controls = [...dialog.querySelectorAll('a[href], button, input, select, textarea')]
    .filter((control) => !control.matches(':disabled') && control.checkVisibility());
  const [from, to] = event.shiftKey ? [controls[0], controls.at(-1)] : [controls.at(-1), controls[0]];
  if (document.activeElement === from && from.type !== 'date') {
    event.preventDefault();
    to.focus();
  }
});
