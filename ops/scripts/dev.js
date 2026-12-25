'use strict';

import { spawn } from 'child_process';
import path from 'path';

const APP_DIR = path.resolve('apps/bouquet');

/**
 * アプリケーション開発タスクを gulp に登録する
 * @param {import('gulp').Gulp} gulp - Gulp インスタンス
 */
export default function (gulp) {
  // 開発用にアプリを起動する（H2、http://localhost:8080/admin/items）。Ctrl+C で止まる
  gulp.task('dev:start', (done) => {
    const isWindows = process.platform === 'win32';
    const gradlew = isWindows ? 'gradlew.bat' : './gradlew';
    console.log('Starting bouquet (http://localhost:8080/admin/items) ...');
    const child = spawn(gradlew, ['bootRun'], { cwd: APP_DIR, stdio: 'inherit', shell: isWindows });
    // Ctrl+C（またはプロセスの終了要求）で止めたときは、正常な停止として扱う
    let stopping = false;
    for (const signal of ['SIGINT', 'SIGTERM']) {
      process.on(signal, () => { stopping = true; });
    }
    child.on('error', done);
    child.on('exit', (code) => {
      if (code === 0 || code === null || stopping) {
        console.log('Stopped bouquet.');
        done();
      } else {
        done(new Error(`bootRun exited with ${code}`));
      }
    });
  });
}
