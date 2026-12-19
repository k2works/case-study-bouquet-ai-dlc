// 画面の小さな動きです。JavaScript が動かなくても、サーバーの側ですべての操作ができます。
(() => {
  "use strict";

  // ---- 送信の途中は、ボタンの文字を変え、もう一度押せなくします ----

  function showBusy(form) {
    const button = form.querySelector(".primary");
    button.dataset.label = button.textContent;
    button.textContent = form.dataset.busy;
    button.disabled = true;
  }

  function showReady(form) {
    const button = form.querySelector(".primary");
    if (button.dataset.label) {
      button.textContent = button.dataset.label;
      button.disabled = false;
    }
  }

  const forms = document.querySelectorAll("form[data-busy]");
  for (const form of forms) {
    form.addEventListener("submit", () => showBusy(form));
  }
  // ブラウザーの「戻る」で、送信の途中の画面がそのまま出ることがあるので、元に戻します
  window.addEventListener("pageshow", () => forms.forEach(showReady));

  // ---- 花束の登録の、使う単品の行を増減します ----

  function setUpRows(rows) {
    const form = rows.closest("form");
    const template = form.querySelector("[data-row-template]");
    const addButton = form.querySelector("[data-add-row]");

    function useInPage(button) {
      // サーバーへ送らずに、この画面の中で動かします
      button.type = "button";
    }

    function numberRows() {
      [...rows.children].forEach((row, index) => {
        for (const part of row.querySelectorAll("[data-label]")) {
          part.setAttribute("aria-label", `${index + 1} ${part.dataset.label}`);
        }
      });
    }

    function addRow() {
      rows.append(template.content.cloneNode(true));
      const row = rows.lastElementChild;
      useInPage(row.querySelector("[data-remove-row]"));
      numberRows();
      row.querySelector("select").focus();
    }

    function removeRow(row) {
      const next = row.previousElementSibling ?? row.nextElementSibling;
      row.remove();
      numberRows();
      (next?.querySelector("select") ?? addButton).focus();
    }

    useInPage(addButton);
    rows.querySelectorAll("[data-remove-row]").forEach(useInPage);
    addButton.addEventListener("click", addRow);
    rows.addEventListener("click", (event) => {
      const button = event.target.closest("[data-remove-row]");
      if (button) {
        removeRow(button.closest("tr"));
      }
    });
  }

  document.querySelectorAll("[data-rows]").forEach(setUpRows);
})();
