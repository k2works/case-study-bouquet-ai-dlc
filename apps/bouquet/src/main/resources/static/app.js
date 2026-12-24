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

    /** 選んだ単品だけが入っている欄に、ひな形の一覧を写します。選んだ単品は変えません。 */
    function fillItems(target) {
      if (target.matches("select[data-short-list]")) {
        const { value } = target;
        const items = template.content.querySelector("select").cloneNode(true);
        target.replaceChildren(...items.children);
        target.value = value;
        target.removeAttribute("data-short-list");
      }
    }

    // 選ぶ項目が 1 万個になると表示が遅いので、欄を使うときに、その欄の分だけ入れます
    form.querySelector("[data-show-items]")?.remove();
    rows.addEventListener("focusin", (event) => fillItems(event.target));
    rows.addEventListener("pointerdown", (event) => fillItems(event.target));
    fillItems(document.activeElement);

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

  // ---- 受注の取り消しの確認を、小窓で出します。動かないときは、確認の画面へのリンクのままです ----

  function setUpCancelDialog(dialog) {
    const opener = document.querySelector("[data-cancel-open]");
    const title = dialog.querySelector("h2");
    if (!opener || typeof dialog.showModal !== "function") {
      return;
    }
    opener.addEventListener("click", (event) => {
      event.preventDefault();
      dialog.showModal();
      // 誤って押さないよう、見出しにキーボードの位置を置きます
      title.focus();
    });
    dialog.querySelector("[data-cancel-close]").addEventListener("click", () => dialog.close());
    // Escape でも「取り消さずに戻る」でも閉じ、開いたボタンへ位置を戻します
    dialog.addEventListener("close", () => opener.focus());
  }

  document.querySelectorAll("dialog#cancel-dialog").forEach(setUpCancelDialog);

  // ---- ログインの期限の 5 分前に知らせ、期限になるとログインの画面へ移ります ----

  /** 経過を見る間隔です。長い待ち時間を 1 回で設定すると、機器の休みの間に止まるので、短く見ます。 */
  const TICK = 5_000;
  /** 見る間隔がこれより空いたら、機器が休みから戻ったか、時計が変わったとみなします。 */
  const GAP = 30_000;
  /** サーバーの答えを待つ長さです。 */
  const TIMEOUT = 10_000;

  function watchSession(area) {
    const warning = document.querySelector("[data-session-warning]");
    let readAt;
    let untilWarning;
    let untilExpiry;
    let tickedAt = Date.now();
    // 最後に始めた確かめの番号と、答えが出た確かめの番号です。古い確かめの答えは使いません
    let started = 0;
    let answered = 0;
    let place = null;
    let extending = false;

    function remember(times, at) {
      readAt = at;
      untilWarning = times.secondsUntilWarning * 1_000;
      untilExpiry = times.secondsUntilExpiry * 1_000;
    }

    function elapsed() {
      return Date.now() - readAt;
    }

    async function ask(address, options) {
      try {
        const response = await window.fetch(address, {
          ...options,
          cache: "no-store",
          signal: window.AbortSignal.timeout(TIMEOUT),
        });
        if (response.ok) {
          return { times: await response.json() };
        }
        if (response.status === 401) {
          const expired = (await response.text()) === "expired";
          return { next: expired ? area.dataset.expiredAddress : area.dataset.signedOutAddress };
        }
      } catch {
        // 通信できないときと、待っても答えがないときは、読めなかったものとして扱います
      }
      return {};
    }

    // 移った先から「戻る」で、今の画面へ戻らないようにします
    function leave(address) {
      window.location.replace(address);
    }

    // ほかの画面でログインし直すと印が替わるので、この画面の送信でも使えるようにします
    function renewCsrf(csrf) {
      for (const input of document.querySelectorAll('input[name="_csrf"]')) {
        input.value = csrf;
      }
    }

    function isWarned() {
      return area.querySelector("[data-session-text]") !== null;
    }

    function keepPlace(element) {
      if (element && element !== document.body && !area.contains(element)) {
        place = element;
      }
    }

    function showWarning() {
      if (!isWarned()) {
        keepPlace(document.activeElement);
        area.replaceChildren(warning.content.cloneNode(true));
      }
    }

    // 知らせの中のボタンを使っていた人を、知らせが出る前にいた場所へ戻します
    function closeWarning(text) {
      const used = area.contains(document.activeElement);
      area.textContent = text;
      if (used) {
        (place?.isConnected ? place : document.getElementById("main")).focus();
      }
    }

    function isCovered() {
      return document.body.style.visibility === "hidden";
    }

    function accept(times, at) {
      remember(times, at);
      renewCsrf(times.csrf);
      document.body.style.visibility = "";
      if (untilWarning <= 0) {
        showWarning();
      } else if (isWarned()) {
        closeWarning("");
      }
    }

    /** 読めなかったとき。strict は、使えると分かるまで画面を出せないときです。 */
    function giveUp(strict) {
      if (strict || isCovered() || elapsed() >= untilExpiry) {
        leave(area.dataset.signedOutAddress);
      } else if (elapsed() >= untilWarning) {
        showWarning();
      }
    }

    async function check(strict) {
      const turn = ++started;
      const at = Date.now();
      const answer = await ask("/session");
      if (turn !== started) {
        return;
      }
      answered = turn;
      if (answer.next) {
        leave(answer.next);
      } else if (answer.times) {
        accept(answer.times, at);
      } else {
        giveUp(strict);
      }
    }

    function isDue() {
      return elapsed() >= untilExpiry || (elapsed() >= untilWarning && !isWarned());
    }

    function tick() {
      if (document.hidden) {
        return;
      }
      const gap = Math.abs(Date.now() - tickedAt);
      tickedAt = Date.now();
      if (gap > GAP) {
        check(true);
      } else if (started === answered && isDue()) {
        check(false);
      }
    }

    function checkAgain(strict) {
      tickedAt = Date.now();
      check(strict);
    }

    /** 先に期限を読み、今の印を受け取ってから送ります。 */
    async function askToExtend() {
      const current = await ask("/session");
      if (!current.times) {
        return current;
      }
      renewCsrf(current.times.csrf);
      return ask("/session/extend", {
        method: "POST",
        body: new window.URLSearchParams({ _csrf: current.times.csrf }),
      });
    }

    async function extend() {
      const at = Date.now();
      const answer = await askToExtend();
      if (answer.next) {
        leave(answer.next);
      } else if (answer.times) {
        // 延ばす前に始めた確かめの答えは、もう使いません
        answered = ++started;
        remember(answer.times, at);
        closeWarning(area.dataset.extended);
      } else if (isWarned()) {
        area.querySelector("[data-session-text]").textContent = area.dataset.failed;
      }
    }

    async function extendOnce() {
      if (!extending) {
        extending = true;
        await extend();
        extending = false;
      }
    }

    remember(area.dataset, Date.now());
    window.setInterval(tick, TICK);
    // 知らせが出た後に別の欄で入力を続けた人は、その欄へ戻します。
    // Tab で通り過ぎただけの部品は覚えません。キーボードで知らせへ移る途中の部品へ戻ってしまうためです
    document.addEventListener("input", (event) => keepPlace(event.target));
    area.addEventListener("pointerdown", () => keepPlace(document.activeElement));
    area.addEventListener("click", (event) => {
      if (event.target.closest("[data-session-extend]")) {
        extendOnce();
      }
    });
    document.addEventListener("visibilitychange", () => {
      if (!document.hidden) {
        checkAgain(false);
      }
    });
    // 離れるときに中身を隠し、「戻る」で写しが出たときは、使えると確かめてから出します
    window.addEventListener("pagehide", () => {
      document.body.style.visibility = "hidden";
    });
    window.addEventListener("pageshow", (event) => {
      if (event.persisted) {
        checkAgain(true);
      }
    });
  }

  document.querySelectorAll("[data-session]").forEach(watchSession);

  // ---- 在庫と入荷予定（S-06）。行の足し外し、使える最後の日、保存していない変更の確かめ ----

  const ISO_DATE = /^\d{4}-\d{2}-\d{2}$/;

  function setUpStockRows(form) {
    function numberRows(rows) {
      [...rows.children].forEach((row, index) => {
        for (const part of row.querySelectorAll("[data-label]")) {
          part.setAttribute("aria-label", `${index + 1} ${part.dataset.label}`);
        }
      });
    }

    function addRow(kind) {
      const rows = form.querySelector(`[data-stock-rows="${kind}"]`);
      const template = form.querySelector(`[data-stock-template="${kind}"]`);
      rows.append(template.content.cloneNode(true));
      const row = rows.lastElementChild;
      row.querySelector("[data-stock-remove]").type = "button";
      numberRows(rows);
      row.querySelector("input:not([type=hidden])").focus();
    }

    function removeRow(row) {
      const rows = row.parentElement;
      const next = row.previousElementSibling ?? row.nextElementSibling;
      const add = form.querySelector(`[data-stock-add="${rows.dataset.stockRows}"]`);
      row.remove();
      numberRows(rows);
      (next?.querySelector("input:not([type=hidden])") ?? add).focus();
    }

    // サーバーへ送らずに、この画面の中で動かします
    form.querySelectorAll("[data-stock-add], [data-stock-remove]").forEach((button) => {
      button.type = "button";
    });
    form.addEventListener("click", (event) => {
      const add = event.target.closest("[data-stock-add]");
      const remove = event.target.closest("[data-stock-remove]");
      if (add) {
        addRow(add.dataset.stockAdd);
      } else if (remove) {
        removeRow(remove.closest("tr"));
      }
    });
  }

  /** 入荷した日を入れたその場で、使える最後の日を出します。答えは、最後に入れた日の分だけを使います。 */
  function setUpUsableUntil(form) {
    const address = form.dataset.usableUntil;
    const asked = new WeakMap();

    async function show(input) {
      const output = input.closest("tr").querySelector("[data-usable-until]");
      const value = input.value;
      asked.set(output, value);
      let text = "";
      if (ISO_DATE.test(value)) {
        try {
          const response = await window.fetch(`${address}?arrivedOn=${encodeURIComponent(value)}`, {
            cache: "no-store",
            credentials: "same-origin",
          });
          const type = response.headers.get("Content-Type") ?? "";
          text = response.ok && type.startsWith("text/plain") ? await response.text() : "";
        } catch {
          text = "";
        }
      }
      if (asked.get(output) === value) {
        output.textContent = text;
      }
    }

    form.addEventListener(
      "input",
      (event) => event.target.matches("[data-lot-date]") && show(event.target),
    );
    form.addEventListener(
      "change",
      (event) => event.target.matches("[data-lot-date]") && show(event.target),
    );
  }

  /** 保存していない変更があるまま別の単品やメニューを選ぶときは、小窓で確かめます。 */
  function setUpLeaveDialog(form) {
    const dialog = document.querySelector("[data-leave-dialog]");
    if (!dialog || typeof dialog.showModal !== "function") {
      return;
    }
    const snapshot = () => JSON.stringify([...new window.FormData(form).entries()]);
    const saved = snapshot();
    let target = null;

    document.addEventListener("click", (event) => {
      const link = event.target.closest("ul.list a, nav a");
      if (link && snapshot() !== saved) {
        event.preventDefault();
        target = link.href;
        dialog.showModal();
      }
    });
    dialog.querySelector("[data-leave-stay]").addEventListener("click", () => dialog.close());
    dialog.querySelector("[data-leave-go]").addEventListener("click", () => {
      window.location.href = target;
    });
  }

  // ---- 在庫推移の単品の選択。JavaScript が動くときは、選ぶだけで切り替えます ----

  document.querySelectorAll("form[data-auto-submit]").forEach((form) => {
    const select = form.querySelector("select");
    select.addEventListener("change", () => form.submit());
  });

  document.querySelectorAll("form[data-stock-form]").forEach((form) => {
    setUpStockRows(form);
    setUpUsableUntil(form);
    setUpLeaveDialog(form);
  });
})();
