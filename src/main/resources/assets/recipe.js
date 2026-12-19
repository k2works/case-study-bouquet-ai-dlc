// 商品の構成の行を、画面を読み直さずに足したり外したりする。
// 動かないときは、同じボタンが受け付ける側に送られ、同じ結果の画面が返る。
(() => {
  'use strict';

  const lines = document.getElementById('recipe-lines');
  const template = document.getElementById('recipe-line');
  if (!lines) {
    return;
  }

  // 欄の番号と名前を、上からの順に付け直す。誤りのまとめのリンクも、この番号を使う。
  function renumber() {
    [...lines.children].forEach((line, index) => {
      line.setAttribute('aria-label', `${index + 1}行目`);
      for (const [name, part] of [['recipeItem', 'itemCode'], ['recipeQuantity', 'quantity']]) {
        const field = line.querySelector(`[name="${name}"]`);
        const error = line.querySelector(`[id="${field.id}-error"]`);
        const label = field.labels[0];
        field.id = `recipe[${index}].${part}`;
        label.htmlFor = field.id;
        if (error) {
          error.id = `${field.id}-error`;
          field.setAttribute('aria-describedby', error.id);
        }
      }
      const remove = line.querySelector('button');
      remove.value = `remove-line-${index}`;
      remove.setAttribute('aria-label', `外す ${index + 1}行目`);
    });
  }

  lines.closest('form').addEventListener('click', (event) => {
    const button = event.target.closest('button[name="action"]');
    if (!button) {
      return;
    }
    event.preventDefault();
    if (button.value === 'add-line') {
      const line = template.content.firstElementChild.cloneNode(true);
      lines.append(line);
      renumber();
      line.querySelector('select').focus();
    } else {
      const line = button.closest('.recipe-line');
      const next = line.nextElementSibling ?? line.previousElementSibling;
      line.remove();
      renumber();
      // 押したボタンがなくなるため、隣の行か「単品を足す」に位置を移す。
      (next?.querySelector('button') ?? document.querySelector('[value="add-line"]')).focus();
    }
  });
})();
