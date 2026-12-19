// 入力の画面の、小さな動き。正しいかどうかは、受け付ける側がすべて確かめ直す。
(() => {
  'use strict';

  // ---- 誤りのまとめに位置を移す ----

  document.querySelector('.error-summary')?.focus();

  // ---- 欄を離れたときに、その欄だけを確かめる ----

  const lengthOf = (value) => [...value].length;
  const halfWidth = (value) => value.trim().normalize('NFKC');
  const grouped = (value) => Number(value).toLocaleString('en-US');

  const CHECKS = {
    text(field) {
      const value = field.value.trim();
      if (!value) {
        return field.dataset.missing;
      }
      return lengthOf(value) > Number(field.dataset.max) ? `${field.dataset.max}文字までで入れてください。` : undefined;
    },
    code(field) {
      return /^[A-Za-z0-9‐‑−-]{1,20}$/.test(halfWidth(field.value))
        ? undefined
        : '半角の英字、数字、ハイフンで、20文字までで入れてください。';
    },
    range(field) {
      const { min, max } = field.dataset;
      const value = halfWidth(field.value);
      const isInRange = /^-?[0-9]{1,9}$/.test(value) && Number(value) >= Number(min) && Number(value) <= Number(max);
      return isInRange ? undefined : `${grouped(min)} から ${grouped(max)} の整数で入れてください。`;
    },
    select(field) {
      return field.value ? undefined : field.dataset.missing;
    },
  };

  function showError(field, message) {
    const id = `${field.id}-error`;
    let error = document.getElementById(id);
    const descriptions = (field.getAttribute('aria-describedby') ?? '').split(' ').filter((one) => one && one !== id);
    if (message) {
      if (!error) {
        error = document.createElement('p');
        error.id = id;
        error.className = 'field-error';
        field.parentElement.append(error);
      }
      error.textContent = message;
      field.setAttribute('aria-invalid', 'true');
      descriptions.push(id);
    } else {
      error?.remove();
      field.removeAttribute('aria-invalid');
    }
    field.setAttribute('aria-describedby', descriptions.join(' '));
  }

  function check(field) {
    // 行を外した後や、保存を始めた後は確かめない。
    if (field.isConnected && !field.form.dataset.sent) {
      showError(field, CHECKS[field.dataset.check](field));
    }
  }

  // ボタンを押している間に文を出すと、ボタンの位置がずれて押せなくなる。離すまで待つ。
  let isPressing = false;
  const waiting = new Set();

  document.addEventListener('pointerdown', () => {
    isPressing = true;
  }, true);
  for (const end of ['pointerup', 'pointercancel']) {
    document.addEventListener(end, () => {
      isPressing = false;
      setTimeout(() => {
        waiting.forEach(check);
        waiting.clear();
      });
    }, true);
  }
  document.addEventListener('focusout', (event) => {
    const field = event.target;
    if (!field.dataset?.check) {
      return;
    }
    if (isPressing) {
      waiting.add(field);
    } else {
      check(field);
    }
  });

  // ---- 保存中の表示と、2 回目を送らないこと ----

  for (const form of document.querySelectorAll('form[method="post"]')) {
    form.addEventListener('submit', (event) => {
      if (form.dataset.sent) {
        event.preventDefault();
        return;
      }
      form.dataset.sent = 'true';
      const button = form.querySelector('button.primary') ?? event.submitter;
      button?.setAttribute('aria-busy', 'true');
      if (form.dataset.busy !== undefined) {
        button.textContent = '記録しています';
      }
    });
  }

  // ---- パスワードを表示する ----

  for (const button of document.querySelectorAll('[data-show-password]')) {
    const field = document.getElementById(button.dataset.showPassword);
    button.hidden = false;
    button.addEventListener('click', () => {
      const isShown = field.type === 'text';
      field.type = isShown ? 'password' : 'text';
      button.setAttribute('aria-pressed', String(!isShown));
    });
    // 見えたままの文字を、ブラウザの入力の履歴に残さない。
    field.form.addEventListener('submit', () => {
      field.type = 'password';
    });
  }
})();
