'use strict';

// どの画面でも使う動き。動かないときも、ふつうの送信と移動で使える

// 失敗を示したときは、そこへ操作の場所を移す
document.querySelector('[data-focus-on-load]')?.focus();

// 送っている間は、押したボタンの文を変えて、押せなくする。同じ data-sending-group のフォームのボタンも押せなくする（BR25.2）
const sendingButtons = (form) => {
  const group = form.dataset.sendingGroup;
  const forms = group
    ? [...document.querySelectorAll('form[data-sending-group]')].filter((each) => each.dataset.sendingGroup === group)
    : [form];
  return forms.flatMap((each) => [...each.querySelectorAll('button')]);
};

const lockSending = (form, button, locked) => {
  if (locked) {
    button.dataset.sendingLabel = button.textContent;
    button.textContent = button.dataset.sending;
  } else if (button.dataset.sendingLabel !== undefined) {
    button.textContent = button.dataset.sendingLabel;
    delete button.dataset.sendingLabel;
    form.querySelectorAll('[data-sent-by-button]').forEach((copy) => copy.remove());
  }
  sendingButtons(form).forEach((each) => {
    each.disabled = locked;
  });
};

document.addEventListener('submit', (event) => {
  const button = event.submitter;
  const form = event.target;
  if (button?.dataset.sending && !('replacesScreen' in form.dataset)) {
    // 押せなくしたボタンの名前と値は送られないので、見えない欄に写してから押せなくする
    if (button.name) {
      const copy = document.createElement('input');
      copy.type = 'hidden';
      copy.name = button.name;
      copy.value = button.value;
      copy.dataset.sentByButton = '';
      form.append(copy);
    }
    lockSending(form, button, true);
  }
});

// 「戻る」で戻ってきたら、送っている間の様子を元に戻す
window.addEventListener('pageshow', () => {
  document.querySelectorAll('button[data-sending-label]').forEach((button) => {
    lockSending(button.form, button, false);
  });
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
  noteRemaining(response);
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
  lockSending(form, button, true);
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
  lockSending(form, button, false);
  status.textContent = '';
  lockPanes(form, false);
  if (!screen || keepsInput(form, notices, screen)) {
    return;
  }
  if ('addsHistory' in screen.main.dataset) {
    previousScreen = { main: document.querySelector('main'), title: document.title };
    nextScreen = screen;
    // 答えがほかのアドレスに移ったときは、そのアドレスを履歴に足す（RD60）
    history.pushState({ nextScreen: true }, '', screen.movedTo ?? location.href);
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
  const changed = [...pane.querySelectorAll('[data-saved-value]')]
    .some((field) => field.value !== field.dataset.savedValue);
  return 'alwaysUnsaved' in pane.dataset || changed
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

// 入力の枠の中のフォームを送るのは、保存か消す操作で、ほかの画面へ移ることではない
document.addEventListener('submit', (event) => {
  const form = event.target;
  if ('replacesScreen' in form.dataset) {
    return;
  }
  if (form.closest('[data-input-pane]')) {
    leaving = true;
    // 画面での確かめで送るのを止めたときは、移っていないので、次に移るときにまた確かめる
    setTimeout(() => {
      if (event.defaultPrevented) {
        leaving = false;
      }
    });
    return;
  }
  holdsMove(event, () => form.requestSubmit(event.submitter), () => form.reset());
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

// 選ぶと、画面の一部（結果の部分）だけを入れ替える。同じアドレスを GET で開き、答えの画面から同じ部分を取り出す。
// 結果の部分には data-part に名前を、data-part-address に示している選び方のアドレスを書く。
// 選ぶ部分の form と、リンクには data-replaces-part に部分の名前を書く。数の文には data-part-status、
// 答えがないときの知らせには data-part-failed に、待っている間の知らせには data-part-loading に、同じ名前を書く。
// 選ぶ部分の部品と、知らせは入れ替えない。
// 操作の場所：部品を選んだときは動かさない。ボタンで送ったときは、答えの data-focus-after-part か、
// 同じ data-part-key のボタンへ移す。リンクは data-focus-after に書いた id へ移す
const partRequests = new Map();

const partNamed = (root, attribute, name) =>
  [...root.querySelectorAll(`[${attribute}]`)].find((element) => element.getAttribute(attribute) === name);

const choiceControls = (name) =>
  [...document.querySelectorAll('form[data-replaces-part]')]
    .filter((form) => form.dataset.replacesPart === name)
    .flatMap((form) => [...form.elements])
    .filter((control) => control.type === 'radio' || control.type === 'checkbox');

// 選択欄。並び（option）は答えに合わせて写し、要素は置き換えない（操作の場所を残すため）
const selectControls = (name) =>
  [...document.querySelectorAll('form[data-replaces-part]')]
    .filter((form) => form.dataset.replacesPart === name)
    .flatMap((form) => [...form.querySelectorAll('select')]);

// 今見えている結果に合う、部品の選び方
const shownChoices = new Map();
const shownSelects = new Map();

const rememberChoices = (name) => {
  shownChoices.set(name, choiceControls(name).map((control) => [control, control.checked]));
  shownSelects.set(name, selectControls(name).map((select) =>
    [select, [...select.options].map((option) => option.cloneNode(true)), select.value]));
};

const setOptions = (select, options, value) => {
  select.replaceChildren(...options.map((option) => option.cloneNode(true)));
  select.value = value;
};

const restoreChoices = (name) => {
  (shownChoices.get(name) ?? []).forEach(([control, checked]) => {
    control.checked = checked;
  });
  (shownSelects.get(name) ?? []).forEach(([select, options, value]) => setOptions(select, options, value));
};

// 答えの選択欄の並びと値を写す。答えに同じ名前の選択欄がなければ変えない
const followSelects = (name, answer) => {
  selectControls(name).forEach((select) => {
    const answered = [...answer.querySelectorAll('select')].find((each) => each.name === select.name);
    if (answered) {
      const options = [...answered.options].map((option) => document.importNode(option, true));
      const chosen = options.find((option) => option.hasAttribute('selected')) ?? options[0];
      setOptions(select, options, chosen?.value ?? '');
    }
  });
};

// 答えの画面の部品の選び方に合わせる。答えに同じ部品がなければ変えない
const followChoices = (name, answer) => {
  const answered = new Map(
    [...answer.querySelectorAll('input[type="radio"], input[type="checkbox"]')]
      .map((control) => [`${control.name}=${control.value}`, control.checked]));
  choiceControls(name).forEach((control) => {
    const checked = answered.get(`${control.name}=${control.value}`);
    if (checked !== undefined) {
      control.checked = checked;
    }
  });
  followSelects(name, answer);
  rememberChoices(name);
};

const addressOf = (base, fields) => {
  const url = new URL(base, location.href);
  url.search = '';
  for (const [key, value] of fields) {
    if (value !== '') {
      url.searchParams.append(key, value);
    }
  }
  return url.href;
};

const failPart = (name) => {
  restoreChoices(name);
  const failed = partNamed(document, 'data-part-failed', name);
  if (failed) {
    failed.hidden = false;
  }
};

const focusAfterPart = (part, trigger) => {
  if (trigger instanceof HTMLAnchorElement) {
    document.getElementById(trigger.dataset.focusAfter)?.focus();
    return;
  }
  if (!(trigger instanceof HTMLButtonElement)) {
    return;
  }
  const key = trigger.dataset.partKey;
  const sameButton = key === undefined
    ? undefined
    : [...part.querySelectorAll('[data-part-key]')].find((button) => button.dataset.partKey === key);
  const target = trigger.getAttribute('aria-expanded') === 'true'
    ? sameButton
    : part.querySelector('[data-focus-after-part]') ?? sameButton;
  target?.focus();
};

const showPart = (name, part, answer, trigger) => {
  const replacement = partNamed(answer, 'data-part', name);
  part.replaceWith(replacement);
  const status = partNamed(document, 'data-part-status', name);
  const answeredStatus = partNamed(answer, 'data-part-status', name);
  if (status && answeredStatus) {
    status.textContent = answeredStatus.textContent;
  }
  followChoices(name, answer);
  history.replaceState(history.state, '', replacement.dataset.partAddress);
  dropAddressValues();
  focusAfterPart(replacement, trigger);
};

const showWholeScreen = (answer, address) => {
  const main = answer.querySelector('main');
  if (!main) {
    throw new Error('画面がない');
  }
  document.querySelector('main').replaceWith(main);
  document.title = answer.title;
  history.replaceState(history.state, '', address);
  const heading = main.querySelector('h1');
  if (heading) {
    heading.tabIndex = -1;
    heading.focus();
  }
};

const replacePart = async (name, address, trigger) => {
  const part = partNamed(document, 'data-part', name);
  if (!part) {
    return;
  }
  partRequests.get(name)?.abort();
  const controller = new AbortController();
  partRequests.set(name, controller);
  const timer = setTimeout(() => controller.abort(), ANSWER_WAIT_MILLIS);
  part.setAttribute('aria-busy', 'true');
  const loading = partNamed(document, 'data-part-loading', name);
  if (loading) {
    loading.hidden = false;
  }
  try {
    const response = await fetch(address, { signal: controller.signal });
    noteRemaining(response);
    // ログインが切れていると、アプリはほかの画面へ転送する。転送先をそのまま開く
    if (response.redirected) {
      location.assign(response.url);
      return;
    }
    const answer = new DOMParser().parseFromString(await response.text(), 'text/html');
    if (partRequests.get(name) !== controller) {
      return;
    }
    partNamed(document, 'data-part-failed', name)?.setAttribute('hidden', '');
    if (partNamed(answer, 'data-part', name)) {
      showPart(name, part, answer, trigger);
    } else {
      // 結果の部分がない答えは、故障の画面。古い本数を残さない
      showWholeScreen(answer, address);
    }
  } catch {
    if (partRequests.get(name) === controller) {
      failPart(name);
    }
  } finally {
    clearTimeout(timer);
    if (partRequests.get(name) === controller) {
      partRequests.delete(name);
      part.removeAttribute('aria-busy');
      if (loading) {
        loading.hidden = true;
      }
    }
  }
};

// 開いたときの選び方を覚える。「戻る」で戻ってきたときも、覚え直す
const rememberAllChoices = () => {
  document.querySelectorAll('[data-part]').forEach((part) => rememberChoices(part.dataset.part));
};
rememberAllChoices();
window.addEventListener('pageshow', rememberAllChoices);

// 知らせのための値を、アドレスから除く。除く名前は、知らせの要素の data-drop-address-values に空白で区切って書く。
// 読み直したり、アドレスを写したりしても、同じ知らせをもう一度出さないため（RD60）
function dropAddressValues() {
  const names = [...document.querySelectorAll('[data-drop-address-values]')]
    .flatMap((element) => element.dataset.dropAddressValues.split(' ').filter(Boolean));
  if (names.length === 0) {
    return;
  }
  const url = new URL(location.href);
  names.forEach((name) => url.searchParams.delete(name));
  if (url.href !== location.href) {
    history.replaceState(history.state, '', url.href);
  }
}
dropAddressValues();

// 画面を入れ替えて示したときも、開いたときと同じく、選び方を覚え、アドレスから知らせの値を除く
document.addEventListener('screenshown', () => {
  rememberAllChoices();
  dropAddressValues();
});

document.addEventListener('change', (event) => {
  const form = event.target.form;
  if (form?.dataset.replacesPart) {
    replacePart(form.dataset.replacesPart, addressOf(form.action, new FormData(form)), event.target);
  }
});

document.addEventListener('submit', (event) => {
  const form = event.target;
  if (!form.dataset.replacesPart) {
    return;
  }
  event.preventDefault();
  replacePart(form.dataset.replacesPart, addressOf(form.action, new FormData(form, event.submitter)), event.submitter);
});

document.addEventListener('click', (event) => {
  const link = event.target.closest('a[data-replaces-part]');
  if (link && !event.ctrlKey && !event.metaKey && !event.shiftKey) {
    event.preventDefault();
    replacePart(link.dataset.replacesPart, link.href, link);
  }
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

// Tab は、開いた窓の中だけを回る。窓が重なっていれば、後に書かれた窓を使う。ただし、終わる前の知らせの窓は、
// 上のメニューの近くに書いてあっても、いつもいちばん前に開くので、開いていればそれを使う（RD52）。
// 日付の欄は、欄の中でも年、月、日を Tab で移るので、ブラウザーに任せる
document.addEventListener('keydown', (event) => {
  const warning = document.getElementById('session-warning');
  const dialog = warning?.open ? warning : [...document.querySelectorAll('dialog[open]')].at(-1);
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

// 答えの画面で開いたまま届いた確認の窓（data-opens-now）は、窓として開き直し、Tab が中だけを回るようにする。
// 閉じたら、data-returns-focus-to に書いた id のボタンへ戻す
// close() は閉じた知らせを後から出すので使わず、open を外してから開き直す
document.querySelectorAll('dialog[data-opens-now][open]').forEach((dialog) => {
  dialog.removeAttribute('open');
  dialog.showModal();
  dialog.addEventListener('close', () => {
    document.getElementById(dialog.dataset.returnsFocusTo)?.focus();
  }, { once: true });
});

// 注文の入力の確かめ（C2。BR23.1 から BR23.6、BR28.1、SD24）。受け取る側の決まりを、欄の data-rule-* から数と名前として読み、
// 同じ順（必須、形の電話番号、長さ、形）で確かめる。誤りの文は data-message-* から読み、textContent でだけ入れる。
// 届け日の範囲は、時刻で変わるので受け取る側だけが確かめる。確定の答えで画面を入れ替えた C2 にも効くよう、document で受ける
const ENTRY_FORM = 'form[data-checks-entry]';
// 見た目の文字の区切り。画面を開いたときに 1 つだけ作る
const graphemes = new Intl.Segmenter('ja', { granularity: 'grapheme' });
const EDGE_SPACES = /^\p{White_Space}+|\p{White_Space}+$/gu;
const CONTROL = /[\p{Cc}\p{Zl}\p{Zp}]/u;
const CONTROL_BUT_LINE_FEED = /(?!\n)[\p{Cc}\p{Zl}\p{Zp}]/u;
const EMAIL_SPACE = /[\p{White_Space}\p{Cc}\p{Zl}\p{Zp}]/u;
const ERROR_KINDS = { required: 'required', tooLong: 'tooLong', badFormat: 'badFormat' };

const normalizeEntry = (text) =>
  text.replace(EDGE_SPACES, '').replaceAll('\r\n', '\n').replaceAll('\r', '\n');

const isPhone = (value, rule) => {
  const digits = [...value].filter((character) => character !== '-').length;
  return value.length <= Number(rule.ruleMaxLength)
    && /^[0-9-]+$/.test(value)
    && rule.ruleDigits.split(' ').map(Number).includes(digits);
};

const isEmail = (value) => {
  const at = value.indexOf('@');
  return at > 0 && at === value.lastIndexOf('@') && at < value.length - 1 && !EMAIL_SPACE.test(value);
};

const isTooLong = (value, rule) => {
  const shown = [...graphemes.segment(value)].length;
  const codePoints = [...value].length;
  return shown > Number(rule.ruleMaxLength ?? Infinity)
    || codePoints > Number(rule.ruleMaxCodePoints ?? Infinity);
};

const hasRightForm = (value, rule) => {
  if (rule.ruleFormat === 'email') {
    return isEmail(value);
  }
  return !(rule.ruleMultiline === 'true' ? CONTROL_BUT_LINE_FEED : CONTROL).test(value);
};

// 欄の誤りの種類。誤りがなければ undefined
const entryErrorOf = (control) => {
  const rule = control.dataset;
  const value = normalizeEntry(control.value);
  if (value === '') {
    return rule.ruleRequired === 'true' ? ERROR_KINDS.required : undefined;
  }
  if (rule.ruleFormat === 'phone') {
    return isPhone(value, rule) ? undefined : ERROR_KINDS.badFormat;
  }
  if (rule.ruleMaxLength !== undefined && isTooLong(value, rule)) {
    return ERROR_KINDS.tooLong;
  }
  return rule.ruleMaxLength === undefined || hasRightForm(value, rule) ? undefined : ERROR_KINDS.badFormat;
};

const entryMessageOf = (control, kind) => ({
  required: control.dataset.messageRequired,
  tooLong: control.dataset.messageTooLong,
  badFormat: control.dataset.messageBadFormat,
})[kind];

const entryControls = () => [...document.querySelectorAll(`${ENTRY_FORM} [data-rule-required]`)];

const describedBy = (control, hasError) => {
  const hint = control.id === 'deliveryDate' ? ['deliveryDate-hint'] : [];
  return [...hint, ...(hasError ? [`${control.id}-error`] : [])].join(' ');
};

const showEntryError = (control, kind) => {
  document.getElementById(`${control.id}-error`)?.remove();
  if (!kind) {
    control.removeAttribute('aria-invalid');
    const described = describedBy(control, false);
    if (described) {
      control.setAttribute('aria-describedby', described);
    } else {
      control.removeAttribute('aria-describedby');
    }
    return;
  }
  const error = document.createElement('p');
  error.className = 'field-error';
  error.id = `${control.id}-error`;
  error.dataset.errorKind = kind;
  error.textContent = `誤り：${entryMessageOf(control, kind)}`;
  control.closest('.field').append(error);
  control.setAttribute('aria-invalid', 'true');
  control.setAttribute('aria-describedby', describedBy(control, true));
};

// 誤りの一覧を、欄の下の誤りから作り直す。なければ一覧を除く
const showEntryErrorList = () => {
  const shown = entryControls()
    .map((control) => [control, document.getElementById(`${control.id}-error`)])
    .filter(([, error]) => error);
  let list = document.querySelector('[data-testid="error-list"]');
  if (shown.length === 0) {
    list?.remove();
    return undefined;
  }
  if (!list) {
    list = document.createElement('div');
    list.className = 'notice error';
    list.tabIndex = -1;
    list.dataset.testid = 'error-list';
    document.querySelector('[data-entry-hint]').before(list);
  }
  const heading = document.createElement('h2');
  heading.textContent = `${shown.length} か所を直してください`;
  const items = document.createElement('ul');
  shown.forEach(([control, error]) => {
    const link = document.createElement('a');
    link.href = `#${control.id}`;
    // 受け取る側だけが示す誤り（届け日の範囲）は、欄の下の文をそのまま使う
    link.textContent = error.textContent.replace(/^誤り：/, '');
    const item = document.createElement('li');
    item.append(link);
    items.append(item);
  });
  list.replaceChildren(heading, items);
  return list;
};

document.addEventListener('submit', (event) => {
  if (!event.target.matches(ENTRY_FORM)) {
    return;
  }
  const errors = entryControls().map((control) => [control, entryErrorOf(control)]);
  if (errors.every(([, kind]) => !kind)) {
    return;
  }
  event.preventDefault();
  errors.forEach(([control, kind]) => showEntryError(control, kind));
  showEntryErrorList().focus();
});

// 誤りを示した欄は、離れたときに確かめ直す
document.addEventListener('focusout', (event) => {
  const control = event.target;
  if (!control.matches?.(`${ENTRY_FORM} [data-rule-required]`) || !document.getElementById(`${control.id}-error`)) {
    return;
  }
  const kind = entryErrorOf(control);
  if (kind !== document.getElementById(`${control.id}-error`).dataset.errorKind) {
    showEntryError(control, kind);
    showEntryErrorList();
  }
});

// 写真の欄（S6）。選んだファイルの中身だけを送って預け、答えの写真の欄の部分と入れ替える。
// blob: と data: のアドレスは作らず、小さく示す写真は、預けたアドレスから読む
const PHOTO_WAIT_MILLIS = 15000;
const PHOTO_SENT_BYTES = 5000001;
const PHOTO_TYPES = ['image/jpeg', 'image/png', 'image/webp'];
const PHOTO_LIMIT_BYTES = 5000000;
const PHOTO_FAILED = '写真を受け取れませんでした。もう一度選んでください';

// 写真の欄がない答え（故障の画面）。問い合わせの番号があれば、知らせの文に添える（NFR11.13）
class PhotoNotHeld extends Error {
  constructor(inquiry) {
    super(inquiry ? `${PHOTO_FAILED}。${inquiry}` : PHOTO_FAILED);
  }
}

document.querySelectorAll('[data-photo-chooser]').forEach((chooser) => {
  chooser.hidden = false;
});

// 写真の扱いに合わせて、登録済みの写真、除く印の知らせ、取り消すボタン、説明の欄を見せる
const showPhotoChange = (area) => {
  const field = area.querySelector('[data-photo-field]');
  const change = field.querySelector('[data-photo-change]').value;
  const current = field.querySelector('[data-current-photo]');
  const show = (selector, shown) => field.querySelectorAll(selector).forEach((element) => {
    element.hidden = !shown;
  });
  show('[data-current-photo]', change === 'keep');
  show('[data-photo-removed]', change === 'remove');
  show('[data-cancels-photo]', change === 'replace');
  const hasPhoto = change === 'replace'
    ? field.querySelector('[data-pending-id]').value !== ''
    : change === 'keep' && current !== null;
  area.querySelector('[data-photo-description]').hidden = !hasPhoto;
};

// 預ける前に、ブラウザーで画像として読めるかを確かめる。形式と大きさは、受け取る側が確かめて理由を返す
const isUnreadable = async (file) => {
  if (!PHOTO_TYPES.includes(file.type) || file.size > PHOTO_LIMIT_BYTES) {
    return false;
  }
  try {
    (await createImageBitmap(file)).close();
    return false;
  } catch {
    return true;
  }
};

const sendPhoto = async (area, file) => {
  const form = area.closest('form');
  const headers = {
    'Content-Type': 'application/octet-stream',
    'X-XSRF-TOKEN': form.elements._csrf.value,
    'X-Photo-Name': encodeURIComponent(file.name),
  };
  if (await isUnreadable(file)) {
    headers['X-Photo-Unreadable'] = 'true';
  }
  const response = await fetch(area.dataset.uploadAddress, {
    method: 'POST',
    headers,
    body: file.slice(0, PHOTO_SENT_BYTES),
    signal: AbortSignal.timeout(PHOTO_WAIT_MILLIS),
  });
  noteRemaining(response);
  // ログインが切れていると、アプリはほかの画面へ転送する。転送先をそのまま開く
  if (response.redirected) {
    leaveTo(() => location.assign(response.url));
    return undefined;
  }
  const answer = new DOMParser().parseFromString(await response.text(), 'text/html');
  const field = answer.querySelector('[data-photo-field]');
  if (!field) {
    throw new PhotoNotHeld(answer.querySelector('[data-inquiry-number]')?.textContent.trim());
  }
  return field;
};

// 答えの写真の欄に、登録済みの写真と除く印の知らせを移して、取り消したときに戻せるようにする
const replacePhotoField = (area, answered) => {
  const field = area.querySelector('[data-photo-field]');
  const kept = field.querySelectorAll('[data-current-photo], [data-photo-removed]');
  answered.querySelector('[data-pending-id]').after(...kept);
  field.replaceWith(answered);
};

const failPhoto = (area, message) => {
  const field = area.querySelector('[data-photo-field]');
  field.querySelector('[data-photo-change]').value = 'replace';
  field.querySelector('[data-pending-id]').value = '';
  field.querySelectorAll('[data-pending-photo], [data-photo-error]').forEach((element) => element.remove());
  const error = document.createElement('p');
  error.id = 'error-photo';
  error.className = 'field-error small';
  error.tabIndex = -1;
  error.dataset.photoError = '';
  error.dataset.testid = 'photo-error';
  error.textContent = message;
  field.querySelector('[data-cancels-photo]').before(error);
};

document.addEventListener('change', async (event) => {
  const input = event.target.closest('[data-photo-input]');
  const file = input?.files[0];
  if (!file) {
    return;
  }
  const area = input.closest('[data-photo-area]');
  const status = area.querySelector('[data-photo-status]');
  // 前の預かりを手放す。答えが来るまで、選んだ写真の番号を送らない
  area.querySelector('[data-pending-id]').value = '';
  input.value = '';
  input.disabled = true;
  status.textContent = '写真を確かめています…';
  try {
    const answered = await sendPhoto(area, file);
    if (!answered) {
      return;
    }
    replacePhotoField(area, answered);
  } catch (failure) {
    failPhoto(area, failure instanceof PhotoNotHeld ? failure.message : PHOTO_FAILED);
  } finally {
    input.disabled = false;
  }
  showPhotoChange(area);
  const error = area.querySelector('[data-photo-error]');
  status.textContent = error ? error.textContent : '写真を預かりました。保存すると、花束に付きます';
  (error ?? input).focus();
});

// 「写真を除く」と「選んだ写真を取り消す」。写真を選ぶことと除くことは、後の操作が勝つ
document.addEventListener('click', (event) => {
  const button = event.target.closest('[data-removes-photo], [data-cancels-photo]');
  if (!button) {
    return;
  }
  const area = button.closest('[data-photo-area]');
  const field = area.querySelector('[data-photo-field]');
  const removes = 'removesPhoto' in button.dataset;
  field.querySelector('[data-photo-change]').value = removes ? 'remove' : 'keep';
  field.querySelector('[data-pending-id]').value = '';
  field.querySelectorAll('[data-pending-photo], [data-photo-error]').forEach((element) => element.remove());
  showPhotoChange(area);
  area.querySelector('[data-photo-status]').textContent = removes
    ? '保存すると、写真と説明を除きます'
    : '選んだ写真を取り消しました';
  area.querySelector('[data-photo-input]').focus();
});

// ログイン中の時計（BR34.4、BR34.5、PD30）。知らせの窓（#session-warning）のあるスタッフの画面（S2 から S6）でだけ動く。
// 終わる時刻は、答えのヘッダーか head の meta の残りの時間を、答えを受けたときのブラウザーの時刻に足して求める。
// setTimeout は 1 つだけ持ち、次の区切り（終わる 2 分前か、終わる時刻）で仕掛け直す
const SESSION_WARNING = document.getElementById('session-warning');
const SESSION_ADDRESS = '/staff/session';
const REMAINING_HEADER = 'Bouquet-Session-Remaining';
const WARNING_MILLIS = 2 * 60 * 1000;
const EXPIRY_ADDRESS = '/staff/session/expiry';
const EXPIRY_WAIT_MILLIS = 5000;
const LOGIN_ADDRESS = '/staff/login';
const EXPIRED_LOGIN = '/staff/login?reason=expired';
const CLOSED_TEXT = 'アプリにつながらないため、画面を閉じました。アプリが動いていることを確かめてから、ログインし直してください';
const ENDS_AT_KEY = 'bouquet.session.endsAt';
const ENDED_KEY = 'bouquet.session.ended';
let sessionEndsAt = 0;
let sessionTimer;
let focusBeforeWarning;

const closeWarning = () => {
  if (!SESSION_WARNING.open) {
    return;
  }
  SESSION_WARNING.close();
  // 覚えた要素がなくなっていれば、本文に戻す
  const back = focusBeforeWarning?.isConnected ? focusBeforeWarning : document.querySelector('main');
  back?.focus();
};

const openWarning = () => {
  if (SESSION_WARNING.open) {
    return;
  }
  focusBeforeWarning = document.activeElement;
  SESSION_WARNING.querySelector('[data-session-failed]').hidden = true;
  SESSION_WARNING.showModal();
  SESSION_WARNING.querySelector('[data-continues-session]').focus();
};

// 時計が鳴ったときと、タブが表に出たときに、今の時刻と終わる時刻を比べる
const checkSessionClock = () => {
  // 画面を閉じたあとは、ほかのタブが終わる時刻を延ばしても何もしない（窓は取り除いてある）
  if (sessionClosed) {
    return;
  }
  sessionEndsAt = latestEndsAt();
  if (Date.now() >= sessionEndsAt) {
    checkExpiry(EXPIRED_LOGIN);
    return;
  }
  if (Date.now() >= sessionEndsAt - WARNING_MILLIS) {
    openWarning();
  }
  scheduleSession();
};

// 延ばさない確かめ（BR34.8、SD43）。5 秒まで待ち、決まった形の答えでなければ undefined を返す
const askExpiry = async () => {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), EXPIRY_WAIT_MILLIS);
  try {
    const response = await fetch(EXPIRY_ADDRESS, { signal: controller.signal, cache: 'no-store' });
    const answer = response.ok ? await response.json() : undefined;
    return typeof answer?.state === 'string' ? answer : undefined;
  } catch {
    return undefined;
  } finally {
    clearTimeout(timer);
  }
};

// 答えがないときは、送ってから 5 秒たったところで、本文と開いているすべての窓を消し、決まった文と S1 へのリンクだけを入れる。
// 受け取る側の状態が分からないので、「終わった」は書かない
const closeScreen = () => {
  clearTimeout(sessionTimer);
  sessionClosed = true;
  leaving = true;
  document.querySelectorAll('dialog').forEach((dialog) => dialog.remove());
  const text = document.createElement('p');
  text.className = 'notice error';
  text.tabIndex = -1;
  text.dataset.testid = 'session-closed';
  text.textContent = CLOSED_TEXT;
  const link = document.createElement('a');
  link.href = LOGIN_ADDRESS;
  link.dataset.testid = 'session-closed-login';
  link.textContent = 'ログインの画面を開く';
  const linkLine = document.createElement('p');
  linkLine.append(link);
  document.querySelector('main').replaceChildren(text, linkLine);
  text.focus();
};

let checkingExpiry = false;
let sessionClosed = false;

// 終わる時刻に着いたら、ページを移らずに確かめる。active なら数え直すだけで、延ばさない（知らせの窓は開いたまま）。
// ended か notLoggedIn なら、離れる前の確認を出さずに target を開く。自分の時計で確かめたときだけ「終わった」を書く
const checkExpiry = async (target, marks = true) => {
  // S1 へ移り始めたあとや、画面を閉じたあとは、ほかのタブの知らせで移り直さない（移っている途中で止めないため）
  if (checkingExpiry || sessionClosed) {
    return;
  }
  checkingExpiry = true;
  const sentAt = Date.now();
  const answer = await askExpiry();
  checkingExpiry = false;
  if (answer?.state === 'active' && Number.isFinite(answer.remainingMillis)) {
    noteEndsAt(Date.now() + answer.remainingMillis);
  } else if (answer?.state === 'ended' || answer?.state === 'notLoggedIn') {
    clearTimeout(sessionTimer);
    sessionClosed = true;
    if (marks) {
      markEnded('expired');
    }
    leaveTo(() => location.assign(target));
  } else {
    setTimeout(closeScreen, Math.max(0, sentAt + EXPIRY_WAIT_MILLIS - Date.now()));
  }
};

const scheduleSession = () => {
  clearTimeout(sessionTimer);
  const now = Date.now();
  const warnAt = sessionEndsAt - WARNING_MILLIS;
  // 2 分より先に延びたら、知らせの窓を閉じる
  if (now < warnAt) {
    closeWarning();
  }
  const next = now < warnAt ? warnAt : sessionEndsAt;
  sessionTimer = setTimeout(checkSessionClock, Math.max(0, next - now));
};

// ブラウザーの保存場所（SD42）。書くのは終わる時刻と「終わった」だけ。使えなければ何も示さず、タブごとに数える
const readStored = (key) => {
  try {
    return localStorage.getItem(key);
  } catch {
    return null;
  }
};

const writeStored = (key, value) => {
  try {
    if (value === null) {
      localStorage.removeItem(key);
    } else {
      localStorage.setItem(key, value);
    }
  } catch {
    // 使えなければ、このタブの中だけで数える（RD54）
  }
};

// どのタブも、いちばん遅い終わる時刻で決める
const latestEndsAt = () => Math.max(sessionEndsAt, Number(readStored(ENDS_AT_KEY)) || 0);

const noteEndsAt = (endsAt) => {
  sessionEndsAt = Math.max(endsAt, latestEndsAt());
  if (sessionEndsAt === endsAt) {
    writeStored(ENDS_AT_KEY, String(endsAt));
  }
  writeStored(ENDED_KEY, null);
  scheduleSession();
};

// 受け取る側が状態を終わらせたと確かめたときだけ書く（BR34.9）。書くたびに値を変え、2 回目もほかのタブに伝える
const markEnded = (reason) => {
  const nonce = globalThis.crypto?.randomUUID?.() ?? String(Math.random());
  writeStored(ENDED_KEY, JSON.stringify({ state: 'ended', reason, at: Date.now(), nonce }));
};

// 「終わった」の理由。読めなければ理由なし
const endedReason = (value) => {
  try {
    return JSON.parse(value)?.reason;
  } catch {
    return undefined;
  }
};

const isLoginAddress = (address) => new URL(address, location.href).pathname === LOGIN_ADDRESS;

// 入り口を通った答えの残りの時間で数え直す（Q9）。入り口が S1 に移したときは「終わった」を書く。ヘッダーのない答えでは何もしない
const noteRemaining = (response) => {
  if (!SESSION_WARNING) {
    return;
  }
  if (response.redirected && isLoginAddress(response.url)) {
    markEnded(new URL(response.url).searchParams.get('reason') === 'expired' ? 'expired' : 'none');
    return;
  }
  const remaining = response.headers.get(REMAINING_HEADER);
  if (remaining !== null && Number.isFinite(Number(remaining))) {
    noteEndsAt(Date.now() + Number(remaining));
  }
};

// ログアウトは fetch で送り、受け取る側の答え（S1 への移動）を受けてから「終わった」を書いて S1 を開く。
// 届かないとき、決まった答えでないときは、フォームをそのまま送り直す（SD39）
const logOut = async (form) => {
  leaving = true;
  try {
    const response = await fetch(form.action, {
      method: 'POST',
      headers: { 'X-XSRF-TOKEN': form.elements._csrf.value },
      signal: AbortSignal.timeout(ANSWER_WAIT_MILLIS),
    });
    if (response.redirected && isLoginAddress(response.url)) {
      markEnded('logout');
      location.assign(response.url);
      return;
    }
  } catch {
    // 下で送り直す
  }
  HTMLFormElement.prototype.submit.call(form);
};

// 「続けて使う」と Esc。入り口を通るアドレスを開くと延びる。答えが届かなければ、窓の中に知らせて開いたままにする
const continueSession = async () => {
  const failed = SESSION_WARNING.querySelector('[data-session-failed]');
  failed.hidden = true;
  try {
    const response = await fetch(SESSION_ADDRESS, { signal: AbortSignal.timeout(ANSWER_WAIT_MILLIS) });
    noteRemaining(response);
    if (response.redirected) {
      leaveTo(() => location.assign(response.url));
      return;
    }
    if (response.status !== 204) {
      throw new Error('続けられない');
    }
    closeWarning();
  } catch {
    failed.hidden = false;
    failed.focus();
  }
};

if (SESSION_WARNING) {
  // ログイン中の画面を開いたら、「終わった」を消す（BR34.9）
  writeStored(ENDED_KEY, null);
  const meta = document.querySelector('meta[name="bouquet-session-remaining"]');
  if (meta) {
    noteEndsAt(Date.now() + Number(meta.content));
  }
  SESSION_WARNING.addEventListener('cancel', (event) => {
    event.preventDefault();
    continueSession();
  });
  SESSION_WARNING.querySelector('[data-continues-session]').addEventListener('click', continueSession);
  // 「ログアウトする」は、離れる前の確認を出さずに送る
  SESSION_WARNING.querySelector('[data-leaves-now]').addEventListener('click', () => {
    leaving = true;
  });
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible') {
      checkSessionClock();
    }
  });
  // 離れる前の確認で止められなかったログアウトの送りだけを、fetch に替える
  document.addEventListener('submit', (event) => {
    if (event.defaultPrevented || !event.target.matches('form[data-logs-out]')) {
      return;
    }
    event.preventDefault();
    logOut(event.target);
  });
  // ほかのタブの書き換え。終わる時刻は数え直し、「終わった」は受け取る側に確かめてから、理由に合わせて S1 を開く
  window.addEventListener('storage', (event) => {
    if (event.key === ENDS_AT_KEY) {
      sessionEndsAt = latestEndsAt();
      scheduleSession();
    } else if (event.key === ENDED_KEY && event.newValue) {
      checkExpiry(endedReason(event.newValue) === 'expired' ? EXPIRED_LOGIN : LOGIN_ADDRESS, false);
    }
  });
}
