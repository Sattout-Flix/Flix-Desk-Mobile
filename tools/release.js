// Puts out a new version, so that every phone with the app hears of it:
//   node tools/release.js version 0.9.1   writes the number; then say what is new in app/src/main/assets/news.json
//   node tools/release.js must 0.12.0      whoever has less than this has to update; 'must none' takes it back. Without it an update is offered, no more
//   node tools/release.js build           builds it, and puts the files of the release into build/release
//   node tools/release.js publish         puts them on GitHub. From then on people are told.
const fs = require('fs'), path = require('path'), crypto = require('crypto'), { execFileSync } = require('child_process');
const root = path.join(__dirname, '..'), at = (...f) => path.join(root, ...f), out = at('build', 'release');
const stop = text => { console.error(text); process.exit(1); };
const run = (what, ...args) => execFileSync(what, args, { cwd: root, stdio: ['ignore', 'pipe', 'inherit'] }).toString().trim();
const gradle = at('app', 'build.gradle.kts'), place = /^val version = "([\d.]+)"/m, name = 'Flix-Desk.apk'; // Keeps this name: the versions on people's phones ask for it.
const app = fs.readFileSync(at('app', 'src', 'main', 'res', 'values', 'strings.xml'), 'utf8').match(/name="app_name">([^<]+)</)[1];
const written = ['app', 'src', 'main', 'assets', 'news.json']; // In the app too: it tells what is new when it is first opened.
const least = ['tools', 'must.txt']; // The oldest version that may still be used. It stays from release to release, so nobody gets past it by skipping one.
const [what, wanted = ''] = process.argv.slice(2), version = fs.readFileSync(gradle, 'utf8').match(place)[1];
// Each part has two digits in the number that Android goes by.
const number = v => v.split('.').reduce((all, part) => all * 100 + +part, 0), good = v => /^\d{1,2}\.\d{1,2}\.\d{1,2}$/.test(v);

if (what === 'version') {
  if (!good(wanted)) stop('which version? such as 0.9.1');
  if (number(wanted) <= number(version)) stop(`${wanted} is not newer than ${version}`);
  fs.writeFileSync(gradle, fs.readFileSync(gradle, 'utf8').replace(place, `val version = "${wanted}"`));
  const site = at('docs', 'app.js'); // The website names it too.
  fs.writeFileSync(site, fs.readFileSync(site, 'utf8').replace(/^  version: "[\d.]+"/m, `  version: "${wanted}"`));
  console.log(`${wanted}. Now its news: ${written.join('/')}.`);
} else if (what === 'must') {
  if (wanted !== 'none' && !good(wanted)) stop('which version? such as 0.12.0, or none');
  if (wanted !== 'none' && number(wanted) > number(version)) stop(`nobody can have ${wanted} yet: this is ${version}`);
  fs.writeFileSync(at(...least), wanted === 'none' ? '' : wanted + '\n');
  console.log(wanted === 'none' ? 'every update is offered, no more' : `whoever has less than ${wanted} has to update, from the next release on`);
} else if (what === 'build') {
  const news = JSON.parse(fs.readFileSync(at(...written), 'utf8'))[version], must = fs.existsSync(at(...least)) ? fs.readFileSync(at(...least), 'utf8').trim() : '';
  if (must && (!good(must) || number(must) > number(version))) stop(`${least.join('/')} asks for ${must}, and this is ${version}`);
  if (!news?.ar?.length || !news.en?.length) stop(`news.json says nothing about ${version}`);
  // By its whole path, as this folder may have spaces in its name.
  const java = process.env.JAVA_HOME ? path.join(process.env.JAVA_HOME, 'bin', 'java') : 'java';
  run(java, '-cp', at('gradle', 'wrapper', 'gradle-wrapper.jar'), 'org.gradle.wrapper.GradleWrapperMain', 'assembleRelease', '-q', '--console=plain', ...process.argv.slice(3));
  const file = fs.readFileSync(at('app', 'build', 'outputs', 'apk', 'release', 'app-release.apk')), sha256 = crypto.createHash('sha256').update(file).digest('hex');
  fs.rmSync(out, { recursive: true, force: true });
  fs.mkdirSync(out, { recursive: true });
  const put = (f, text) => fs.writeFileSync(path.join(out, f), text), list = all => all.map(([title, text]) => `- **${title}**: ${text}`).join('\n');
  put(name, file);
  // What the app on a phone reads (Updates.kt).
  put('latest.json', JSON.stringify({ version, size: file.length, sha256, ...(must && { must }), news }) + '\n');
  put('notes.md', `<div dir="rtl">\n\n${list(news.ar)}\n\n</div>\n\n${list(news.en)}\n\n---\n\n**${name}** is all you need. From 0.9.0 on the app finds a new version by itself, and your settings stay.\n\nSHA-256: \`${sha256}\`\n`);
  console.log(`${version}: ${file.length} bytes, ${sha256}`);
  console.log(must ? `REQUIRED for everyone below ${must}` : 'offered, not required');
} else if (what === 'publish') {
  const told = JSON.parse(fs.readFileSync(path.join(out, 'latest.json'), 'utf8')), file = fs.readFileSync(path.join(out, name));
  if (told.version !== version || told.sha256 !== crypto.createHash('sha256').update(file).digest('hex')) stop('build it first');
  if (run('git', 'status', '--porcelain')) stop('there are changes that are not committed');
  run('git', 'push', '-q');
  console.log(run('gh', 'release', 'create', `v${version}`, path.join(out, name), path.join(out, 'latest.json'), '--title', `${app} ${version}`, '--notes-file', path.join(out, 'notes.md'), '--target', run('git', 'rev-parse', 'HEAD')));
} else stop('version, must, build or publish');
