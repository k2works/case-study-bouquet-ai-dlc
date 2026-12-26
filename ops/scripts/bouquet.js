'use strict';

import path from 'path';
import fs from 'fs';
import { spawn } from 'child_process';

// ============================================
// 設定
// ============================================

/** アプリの場所 */
const APP_DIR = path.join('apps', 'bouquet');

/** Maven が作るものの場所（git の対象外） */
const TARGET_DIR = path.resolve(APP_DIR, 'target');

/** Maven が組み立てる jar */
const BUILT_JAR = path.join(TARGET_DIR, 'bouquet.jar');

/** 起動に使う jar の写しの置き場所 */
const RUN_DIR = path.join(TARGET_DIR, 'run');

/**
 * Java の指定
 * jdk.net.unixdomain.tmpdir は、Java が内部の通信に使う一時ファイルを置く場所。
 * PC によっては、ふだんの一時フォルダーに作れず、起動に失敗するため、アプリの中の場所にする
 */
const JAVA_OPTIONS = ['-Xmx512m', `-Djdk.net.unixdomain.tmpdir=${RUN_DIR}`];

// ============================================
// ヘルパー関数
// ============================================

/**
 * コマンドを動かし、端末の入力と表示をそのまま渡す
 * Ctrl+C は同じ端末の子にも届くので、こちらは先に終わらず、子が終わるのを待つ
 * @param {string} command - 実行するコマンド
 * @param {string[]} args - 引数
 * @param {Object} [opts] - spawn オプション
 * @returns {Promise<boolean>} Ctrl+C で止めたときは true
 */
function run(command, args, opts = {}) {
  return new Promise((resolve, reject) => {
    let stopped = false;
    const onStop = () => {
      stopped = true;
    };
    process.on('SIGINT', onStop);
    const child = spawn(command, args, { stdio: 'inherit', ...opts });
    const finish = (settle) => {
      process.off('SIGINT', onStop);
      settle();
    };
    child.on('error', (error) => finish(() => reject(error)));
    child.on('close', (code) =>
      finish(() => {
        if (code === 0 || stopped) {
          resolve(stopped);
        } else {
          reject(new Error(`失敗しました（終了コード ${code}）`));
        }
      })
    );
  });
}

/**
 * Maven を動かす
 * @param {string[]} args - 引数（決まった文字だけを渡す）
 * @returns {Promise<boolean>} Ctrl+C で止めたときは true
 */
function maven(args) {
  const all = ['-B', '-ntp', '-f', path.join(APP_DIR, 'pom.xml'), ...args];
  // Windows の mvn は .cmd なので、cmd.exe から動かす
  return process.platform === 'win32'
    ? run('cmd.exe', ['/d', '/c', 'mvn.cmd', ...all])
    : run('mvn', all);
}

/**
 * 前の起動が強制終了されて残った、jar の写しを消す。動いているものは残す
 */
function removeLeftJars() {
  for (const name of fs.readdirSync(RUN_DIR)) {
    const owner = /^bouquet-(\d+)\.jar$/.exec(name);
    if (!owner || isRunning(Number(owner[1]))) {
      continue;
    }
    try {
      fs.rmSync(path.join(RUN_DIR, name), { force: true });
    } catch (error) {
      // 起動のコマンドだけが終わり、アプリが動き続けていると、消せない。次の起動で、もう一度試す
      console.warn(`前の起動の写しを消せませんでした（${error.code}）: ${name}`);
    }
  }
}

/**
 * プロセスが動いているかを調べる（合図は送らない）
 * @param {number} pid - プロセスの番号
 * @returns {boolean} 動いていれば true
 */
function isRunning(pid) {
  try {
    process.kill(pid, 0);
    return true;
  } catch (error) {
    return error.code === 'EPERM';
  }
}

/**
 * アプリを組み立てて動かす
 * 動いている jar は上書きできないため、写しを動かす。終わったら写しを消す
 * @param {string[]} args - アプリに渡す指定
 * @param {Object} [env] - 足す環境変数
 */
async function buildAndRun(args, env = {}) {
  if (await maven(['-q', 'package', '-DskipTests'])) {
    return;
  }
  fs.mkdirSync(RUN_DIR, { recursive: true });
  removeLeftJars();
  const jar = path.join(RUN_DIR, `bouquet-${process.pid}.jar`);
  fs.copyFileSync(BUILT_JAR, jar);
  try {
    await run('java', [...JAVA_OPTIONS, '-jar', jar, ...args], {
      env: { ...process.env, ...env },
    });
  } finally {
    fs.rmSync(jar, { force: true });
  }
}

// ============================================
// Gulp タスク
// ============================================

export default function (gulp) {
  /**
   * アプリを組み立てて起動する（Ctrl+C で止める）
   * BOUQUET_PORT で番号、BOUQUET_VAR_DIR でデータと記録の置き場所を変えられる
   */
  gulp.task('bouquet:start', () => buildAndRun([]));

  /**
   * デモを起動する（Ctrl+C で止める）。デモ専用の置き場所に、架空のデータを毎回作り直し、架空のスタッフを登録する。
   * ログイン画面には、そのスタッフのログイン名とパスワードが入った状態で出る。ふだんのデータには触れない
   */
  gulp.task('bouquet:demo', () =>
    buildAndRun(['demo'], {
      BOUQUET_VAR_DIR: path.join(APP_DIR, 'var-demo'),
    })
  );

  /**
   * スタッフを登録する。アプリを止めてから動かす
   * パスワードは、アプリが端末から直接受け取る
   */
  gulp.task('bouquet:staff', () => buildAndRun(['register-staff']));

  /**
   * スタッフのパスワードを再設定する。アプリを止めてから動かす
   * 新しいパスワードは、アプリが端末から 2 回、直接受け取る。その人のログイン中の状態は終わる
   */
  gulp.task('bouquet:staff-password', () => buildAndRun(['reset-password']));

  /**
   * スタッフの利用を止める。アプリを止めてから動かす
   * 確かめのため、ログイン名を 2 回尋ねる。その人のログイン中の状態は終わる
   */
  gulp.task('bouquet:staff-disable', () => buildAndRun(['disable-staff']));

  /**
   * 架空のデータから作り直す。アプリを止めてから動かす
   * 消す対象を示して尋ね、「はい」と打ったときだけ進む。スタッフも消える
   */
  gulp.task('bouquet:reset', () => buildAndRun(['reset']));

  /**
   * 検査をまとめて動かす（書き方、組み立て、試験、画面の試験、カバレッジ）
   */
  gulp.task('bouquet:verify', () => maven(['verify']));

  /**
   * 速さ、8 人の同時利用、ログインの時間の差、強制終了を測る（9 分ほど。ほかの重い作業を止めてから動かす）
   * データは一時のフォルダーに作り、今のデータには触れない。結果は apps/bouquet/target/perf に残す
   */
  gulp.task('bouquet:perf', () => maven(['verify', '-Pperf']));
}
