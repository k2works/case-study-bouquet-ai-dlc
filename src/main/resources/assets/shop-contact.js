// 得意先向けの見え方を、入力に合わせて示す（F15）。
(() => {
  'use strict';

  const phoneNumber = document.getElementById('phoneNumber');
  const receptionHours = document.getElementById('receptionHours');
  const preview = document.getElementById('contact-preview');

  function show() {
    const number = phoneNumber.value.trim().normalize('NFKC').replace(/[‐‑−]/g, '-');
    const hours = receptionHours.value.trim();
    preview.textContent = number || hours ? `お問い合わせ ${number}（${hours}）` : '';
  }

  phoneNumber.addEventListener('input', show);
  receptionHours.addEventListener('input', show);
})();
