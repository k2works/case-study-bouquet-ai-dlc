// 選んだ写真を、保存の前に小さく見せる（F14）。大きさと種類は form.js が先に確かめる。
(() => {
  'use strict';

  const field = document.getElementById('photo');
  const preview = document.getElementById('photo-preview');
  if (!field) {
    return;
  }
  const canvas = preview.querySelector('canvas');
  let latest = 0;

  // 枠に収まるように、縦横の割合を保って真ん中に描く。
  function draw(picture) {
    const scale = Math.min(canvas.width / picture.width, canvas.height / picture.height, 1);
    const width = picture.width * scale;
    const height = picture.height * scale;
    const context = canvas.getContext('2d');
    context.clearRect(0, 0, canvas.width, canvas.height);
    context.drawImage(picture, (canvas.width - width) / 2, (canvas.height - height) / 2, width, height);
  }

  // form.js より後に動くように、画面全体で受ける。
  document.addEventListener('change', async (event) => {
    if (event.target !== field) {
      return;
    }
    latest += 1;
    const own = latest;
    preview.hidden = true;
    const file = field.files[0];
    if (!file) {
      return;
    }
    document.getElementById('photo-lost')?.remove();
    if (field.getAttribute('aria-invalid')) {
      return;
    }
    let picture;
    try {
      picture = await createImageBitmap(file);
    } catch {
      // このブラウザで開けなくても、正しい写真かは受け付ける側が確かめる。
      return;
    }
    // 読んでいる間に選び直していたら、古い写真は見せない。
    if (own === latest) {
      draw(picture);
      preview.hidden = false;
    }
    picture.close();
  });
})();
