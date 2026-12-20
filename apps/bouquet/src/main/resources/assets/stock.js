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

// 入荷の窓（data-receipt）。行の「入荷した」（data-receives）で開く。
// 判断はアプリがもう一度行うので、ここでは押せるかどうかと、尋ねるかどうかの見せ方だけを決める
const receiptWindow = () => document.querySelector('[data-receipt]');
const field = (scope, name) => scope.querySelector(`[name="${name}"]`);
const rowValues = (row) =>
  ['arrivalId', 'expectedOn', 'arrivalQuantity'].map((name) => field(row, name).value);

// 画面を開いたときから変わっていない、保存済みの行か
const isSavedRow = (row, pane) => {
  const opened = ['openedArrivalId', 'openedExpectedOn', 'openedArrivalQuantity']
    .map((name) => [...pane.querySelectorAll(`[name="${name}"]`)].map((input) => input.value));
  const [arrivalId, expectedOn, quantity] = rowValues(row);
  const position = arrivalId === '' ? -1 : opened[0].indexOf(arrivalId);
  return position >= 0 && opened[1][position] === expectedOn && opened[2][position] === quantity;
};

// 「入荷した」を押せない理由。押せるなら空（BR11.6、BR13.4）
const blockedReason = (row) => {
  if (!receiptWindow().dataset.countedOn) {
    return '先に、現在の在庫を入力してください';
  }
  const pane = row.closest('[data-input-pane]');
  if ('alwaysUnsaved' in pane.dataset || !isSavedRow(row, pane)) {
    return '保存すると押せます';
  }
  return isPaneUnsaved(document.querySelector('[data-testid="stock-pane"]'))
    ? '現在の在庫を保存するか、入力を元に戻すと押せます'
    : '';
};

// 押せないときも操作の場所を置けるように、disabled ではなく aria-disabled を使う
const updateReceiveButtons = () => {
  document.querySelectorAll('[data-receives]').forEach((button, index) => {
    const row = button.closest('[data-row]');
    const reason = row.querySelector('[data-receive-reason]');
    const text = blockedReason(row);
    button.hidden = false;
    button.setAttribute('aria-disabled', String(text !== ''));
    reason.id = `receive-reason-${index}`;
    reason.hidden = text === '';
    if (reason.textContent !== text) {
      reason.textContent = text;
    }
    if (text) {
      button.setAttribute('aria-describedby', reason.id);
    } else {
      button.removeAttribute('aria-describedby');
    }
  });
};

const showQuestion = (shown) => {
  const question = receiptWindow().querySelector('[data-counted-question]');
  question.hidden = !shown;
  question.disabled = !shown;
  if (!shown) {
    question.querySelectorAll('[type="radio"]').forEach((choice) => {
      choice.checked = false;
    });
    question.querySelector('[data-choice-missing]').textContent = '';
  }
};

// 本数が 1 以上で、入荷日が在庫を入力した日と同じか前のときだけ尋ねる（BR11.3、BR11.5）
const decideQuestion = () => {
  const receipt = receiptWindow();
  const arrivedOn = field(receipt, 'receivedOn').value;
  const quantity = field(receipt, 'receivedQuantity').value.trim();
  showQuestion(
    arrivedOn !== '' && arrivedOn <= receipt.dataset.countedOn
      && /^[0-9]+$/.test(quantity) && Number(quantity) > 0);
};

const openReceipt = (row) => {
  const receipt = receiptWindow();
  const [arrivalId, expectedOn, quantity] = rowValues(row);
  const { today } = receipt.dataset;
  // 前に開いたときの知らせと誤りを残さない
  receipt.querySelector('[data-receipt-message]').replaceChildren();
  receipt.querySelectorAll('.field .field-error').forEach((error) => error.remove());
  receipt.querySelectorAll('[aria-invalid]').forEach((input) => {
    input.removeAttribute('aria-invalid');
    input.removeAttribute('aria-describedby');
  });
  receipt.querySelectorAll('[data-answer-unknown], [data-answer-refused]').forEach((notice) => {
    notice.hidden = true;
  });
  field(receipt, 'receivedArrivalId').value = arrivalId;
  field(receipt, 'receivedOn').value = expectedOn > today ? today : expectedOn;
  field(receipt, 'receivedQuantity').value = quantity;
  showQuestion(false);
  decideQuestion();
  receipt.showModal();
};

// アプリから返されたら、窓を開き直す。閉じたときに戻れるように、先に行のボタンへ操作の場所を置く（RD16）
const reopenReceipt = () => {
  const receipt = receiptWindow();
  const arrivalId = field(receipt, 'receivedArrivalId').value;
  const row = [...document.querySelectorAll('[data-row]')]
    .find((candidate) => field(candidate, 'arrivalId')?.value === arrivalId);
  row?.querySelector('[data-receives]')?.focus();
  receipt.showModal();
  (receipt.querySelector('[data-focus-on-load]')
    ?? receipt.querySelector('[data-counted-question]:enabled [type="radio"]'))?.focus();
};

const prepareReceipt = () => {
  const receipt = receiptWindow();
  if (!receipt) {
    return;
  }
  updateReceiveButtons();
  if ('opensNow' in receipt.dataset) {
    delete receipt.dataset.opensNow;
    reopenReceipt();
  }
};

prepareReceipt();
document.addEventListener('screenshown', prepareReceipt);

document.addEventListener('click', (event) => {
  const button = event.target.closest('[data-receives]');
  if (button && button.getAttribute('aria-disabled') === 'false') {
    openReceipt(button.closest('[data-row]'));
  } else if (receiptWindow()) {
    updateReceiveButtons();
  }
});

['input', 'change'].forEach((type) => {
  document.addEventListener(type, (event) => {
    if (event.target.matches('[name="receivedOn"], [name="receivedQuantity"]')) {
      decideQuestion();
    } else if (event.target.matches('[name="alreadyCounted"]')) {
      receiptWindow().querySelector('[data-choice-missing]').textContent = '';
    } else if (receiptWindow()) {
      updateReceiveButtons();
    }
  });
});

// 尋ねているのに選んでいなければ、送らずに知らせる
document.addEventListener('submit', (event) => {
  const question = receiptWindow()?.querySelector('[data-counted-question]:enabled');
  if (event.submitter?.matches('[data-moves-receipt]')
      && question && !question.querySelector(':checked')) {
    event.preventDefault();
    event.stopPropagation();
    question.querySelector('[data-choice-missing]').textContent = 'どちらかを選んでください';
    question.querySelector('[type="radio"]').focus();
  }
}, { capture: true });
