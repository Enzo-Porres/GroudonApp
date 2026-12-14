/* Compila y firma groudon.apk sin Gradle ni dependencias.   Uso: node android/build.cjs
   Requiere un JDK y el SDK de Android (platforms + build-tools). Si el SDK no está en las rutas
   habituales, indícalo en ANDROID_HOME. La clave de firma se crea la primera vez en esta carpeta:
   guárdala, porque sin ella no se podrán instalar actualizaciones encima de la app actual. */
'use strict';
const { execFileSync } = require('child_process'), fs = require('fs'), path = require('path'), os = require('os'), crypto = require('crypto');
const VERSION = { code: 1, name: '1.0' };      // súbelo en cada APK nuevo
const here = __dirname, root = path.dirname(here), out = path.join(here, 'build'), exe = process.platform === 'win32' ? '.exe' : '';

const sdk = [process.env.ANDROID_HOME, process.env.ANDROID_SDK_ROOT, path.join(os.homedir(), 'Android/Sdk'), path.join(os.homedir(), 'AppData/Local/Android/Sdk'), path.join(os.homedir(), 'Library/Android/sdk')]
  .find(p => p && fs.existsSync(path.join(p, 'platforms')) && fs.existsSync(path.join(p, 'build-tools')));
if (!sdk) throw new Error('No se encontró el SDK de Android. Define ANDROID_HOME.');
const newest = dir => fs.readdirSync(dir).sort((a, b) => a.localeCompare(b, 'en', { numeric: true })).pop();
const tools = path.join(sdk, 'build-tools', newest(path.join(sdk, 'build-tools')));
const platform = path.join(sdk, 'platforms', newest(path.join(sdk, 'platforms')), 'android.jar');
const java = name => process.env.JAVA_HOME ? path.join(process.env.JAVA_HOME, 'bin', name + exe) : name;
const run = (cmd, args) => execFileSync(cmd, args, { stdio: ['ignore', 'inherit', 'inherit'], cwd: here });
const files = (dir, ext) => fs.readdirSync(dir, { recursive: true }).filter(f => f.endsWith(ext)).map(f => path.join(dir, f));

fs.rmSync(out, { recursive: true, force: true });
fs.mkdirSync(path.join(out, 'assets'), { recursive: true });
fs.copyFileSync(path.join(root, 'index.html'), path.join(out, 'assets/index.html'));      // copia para la primera apertura sin red

run(path.join(tools, 'aapt2' + exe), ['compile', '--dir', 'res', '-o', 'build/res.zip']);
run(path.join(tools, 'aapt2' + exe), ['link', '-o', 'build/base.apk', '-I', platform, '--manifest', 'AndroidManifest.xml', '--java', 'build/gen', '-A', 'build/assets',
  '--min-sdk-version', '24', '--target-sdk-version', '34', '--version-code', String(VERSION.code), '--version-name', VERSION.name, 'build/res.zip']);
run(java('javac'), ['-nowarn', '-Xlint:-options', '-encoding', 'UTF-8', '-source', '8', '-target', '8', '-classpath', platform, '-d', 'build/classes', ...files(path.join(here, 'src'), '.java'), ...files(path.join(out, 'gen'), '.java')]);
run(java('java'), ['-cp', path.join(tools, 'lib/d8.jar'), 'com.android.tools.r8.D8', '--release', '--min-api', '24', '--lib', platform, '--output', 'build', ...files(path.join(out, 'classes'), '.class')]);
run(java('jar'), ['-uf', 'build/base.apk', '-C', 'build', 'classes.dex']);
run(path.join(tools, 'zipalign' + exe), ['-f', '4', 'build/base.apk', 'build/aligned.apk']);

const key = path.join(here, 'groudon.keystore'), pass = path.join(here, 'keystore.pass');
if (!fs.existsSync(key)) {
  fs.writeFileSync(pass, crypto.randomBytes(18).toString('base64url'));
  run(java('keytool'), ['-genkeypair', '-keystore', key, '-storetype', 'PKCS12', '-storepass:file', pass, '-alias', 'groudon', '-keyalg', 'RSA', '-keysize', '2048', '-validity', '10950', '-dname', 'CN=Groudon']);
}
const signer = path.join(tools, 'lib/apksigner.jar'), apk = path.join(root, 'groudon.apk');
run(java('java'), ['-jar', signer, 'sign', '--ks', key, '--ks-pass', 'file:' + pass, '--v4-signing-enabled', 'false', '--out', apk, 'build/aligned.apk']);
run(java('java'), ['-jar', signer, 'verify', '--print-certs', apk]);
fs.rmSync(out, { recursive: true, force: true });
console.log(`Listo: ${apk} (${Math.round(fs.statSync(apk).size / 1024)} KB)`);
