'use strict';

import { execFileSync } from 'child_process';

/**
 * デモ環境（Heroku）の配備タスク。手順は docs/operation/bouquet/demo_environment.md
 * 配備のブランチは take-4。確かめを飛ばすときだけ DEMO_SKIP_GUARD=1 を付ける（理由を記録する）。
 */
const APP = process.env.DEMO_APP || 'bouquet-demo';
const BRANCH = process.env.DEMO_BRANCH || 'take-4';
const APP_DIR = 'apps/bouquet';
const CI_WORKFLOW = 'bouquet-ci.yml';
const IMAGE = `registry.heroku.com/${APP}/web`;
const LABEL = 'org.opencontainers.image.revision';

const isWindows = process.platform === 'win32';

/** コマンドを実行し、標準出力を返す（capture=false なら画面にそのまま出す） */
function run(cmd, args, { capture = false } = {}) {
  const shell = isWindows && cmd === 'heroku';
  return execFileSync(cmd, args, {
    encoding: 'utf8',
    stdio: capture ? ['ignore', 'pipe', 'inherit'] : 'inherit',
    shell,
  });
}

const git = (...args) => run('git', args, { capture: true }).trim();

function head() {
  return git('rev-parse', 'HEAD');
}

/** 配備の確かめ。作業ツリー、ブランチ、push 済み、アプリの CI。 */
function guard() {
  if (process.env.DEMO_SKIP_GUARD === '1') {
    console.warn('Warning: DEMO_SKIP_GUARD=1 のため、配備の確かめを飛ばします。理由を記録してください。');
    return;
  }
  if (git('status', '--porcelain') !== '') {
    throw new Error('作業ツリーに変更があります。コミットしてください。');
  }
  if (git('rev-parse', '--abbrev-ref', 'HEAD') !== BRANCH) {
    throw new Error(`${BRANCH} から配備してください。`);
  }
  git('fetch', 'origin', BRANCH);
  try {
    git('merge-base', '--is-ancestor', 'HEAD', `origin/${BRANCH}`);
  } catch {
    throw new Error(`HEAD が origin/${BRANCH} にありません。push して CI を待ってください。`);
  }
  const appCommit = git('log', '-1', '--format=%H', '--', APP_DIR);
  const runs = JSON.parse(run('gh', ['run', 'list', '--workflow', CI_WORKFLOW, '--commit', appCommit,
    '--json', 'conclusion', '--limit', '5'], { capture: true }));
  if (!runs.some((r) => r.conclusion === 'success')) {
    throw new Error(`アプリを最後に変えたコミット ${appCommit.slice(0, 7)} の CI が success ではありません。`);
  }
}

function build() {
  guard();
  const sha = head();
  console.log(`Building demo image for ${sha.slice(0, 7)} ...`);
  run('docker', ['buildx', 'build', '--target', 'demo', '--provenance=false', '--sbom=false',
    '--label', `${LABEL}=${sha}`,
    '--output', `type=image,name=${IMAGE},oci-mediatypes=false`, APP_DIR]);
}

function push() {
  const label = run('docker', ['image', 'inspect', IMAGE, '--format', `{{index .Config.Labels "${LABEL}"}}`],
    { capture: true }).trim();
  if (process.env.DEMO_SKIP_GUARD !== '1' && label !== head()) {
    throw new Error('手元のイメージが HEAD から作ったものではありません。demo:deploy:build を先に実行してください。');
  }
  run('docker', ['push', IMAGE]);
}

function release() {
  const sha = head();
  run('heroku', ['container:release', 'web', '-a', APP]);
  run('heroku', ['ps:type', 'web=eco', '-a', APP]);
  run('heroku', ['config:set', '-a', APP, `DEMO_REVISION=${sha}`]);
  console.log(`\nDeployed ${sha.slice(0, 7)} to https://${APP}.herokuapp.com/ （確認: npm run demo:status）`);
}

/**
 * デモ環境タスクを gulp に登録する
 * @param {import('gulp').Gulp} gulp - Gulp インスタンス
 */
export default function (gulp) {
  const task = (name, fn) => gulp.task(name, (done) => {
    try { fn(); done(); } catch (error) { done(error); }
  });

  task('demo:deploy:build', build);
  task('demo:deploy:push', push);
  task('demo:deploy:release', release);
  gulp.task('demo:deploy', gulp.series('demo:deploy:build', 'demo:deploy:push', 'demo:deploy:release'));

  // 状態の確認（dyno、Config Vars、最近のリリース）
  task('demo:status', () => {
    run('heroku', ['ps', '-a', APP]);
    run('heroku', ['config', '-a', APP]);
    run('heroku', ['releases', '-a', APP, '-n', '5']);
  });
  // デモの前: 再起動してデータを初期状態に戻す
  task('demo:restart', () => run('heroku', ['restart', '-a', APP]));
  task('demo:logs', () => run('heroku', ['logs', '--tail', '-a', APP]));
  // 停止と再開（課金の時間も止まる）
  task('demo:stop', () => run('heroku', ['ps:scale', 'web=0', '-a', APP]));
  task('demo:start', () => run('heroku', ['ps:scale', 'web=1', '-a', APP]));
}
