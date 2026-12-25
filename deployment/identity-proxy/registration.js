// Asks each browser for a small calculation before it registers someone. Nobody has to read or solve
// anything, and nothing is sent to other companies. It stops simple scripts and makes each attempt cost;
// the email confirmation and the limits of nginx.conf cover the rest.
import crypto from 'crypto';

const webCrypto = globalThis.crypto;

const COOKIE = 'koinonia_registro';
const VALID_MINUTES = 30;
// Someone may correct the form several times before it is accepted.
const USES = 10;
// Leading zero bits of the hash: about 65,000 attempts, one or two seconds in a phone.
const DIFFICULTY = 16;

// Random and only in memory: restarting the proxy just asks for the calculation again.
function secret() {
    const store = ngx.shared.calculation;
    if (!store.has('secret')) {
        store.add('secret', random(32));
    }
    return store.get('secret');
}

function random(bytes) {
    return Buffer.from(webCrypto.getRandomValues(new Uint8Array(bytes))).toString('hex');
}

// Tied to the address, so one calculation is not shared by many machines.
function sign(r, text) {
    return crypto.createHmac('sha256', secret()).update(`${network(r)} ${text}`).digest('hex');
}

function isSolved(challenge, answer) {
    const hash = crypto.createHash('sha256').update(`${challenge}.${answer}`).digest('hex');
    return parseInt(hash.slice(0, 8), 16) >>> (32 - DIFFICULTY) === 0;
}

// 'yes' to go on, 'no' to ask for the calculation. Only sending the form spends a use.
function check(r) {
    const value = r.variables[`cookie_${COOKIE}`] || '';
    const parts = value.split('.');
    if (parts.length !== 4 || !/^[0-9]{1,10}$/.test(parts[3])) {
        return 'no';
    }
    const text = `${parts[0]}.${parts[1]}`;
    if (sign(r, text) !== parts[2] || Number(parts[0]) < Date.now() || !isSolved(`${text}.${parts[2]}`, parts[3])) {
        return 'no';
    }
    if (r.method !== 'POST') {
        return 'yes';
    }
    return ngx.shared.calculation_uses.incr(parts[1], 1, 0, VALID_MINUTES * 60000) <= USES ? 'yes' : 'no';
}

function ask(r) {
    const text = `${Date.now() + VALID_MINUTES * 60000}.${random(16)}`;
    const challenge = `${text}.${sign(r, text)}`;
    const nonce = random(16);
    // A form that was sent is not lost: the browser goes back to it.
    const next = r.method === 'POST' ? 'history.back()' : 'location.reload()';
    r.headersOut['Content-Type'] = 'text/html; charset=utf-8';
    r.headersOut['Cache-Control'] = 'no-store';
    r.headersOut['X-Content-Type-Options'] = 'nosniff';
    r.headersOut['Referrer-Policy'] = 'no-referrer';
    r.headersOut['Content-Security-Policy'] = `default-src 'none'; script-src 'nonce-${nonce}'; ` +
        `style-src 'nonce-${nonce}'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'`;
    r.return(200, `<!doctype html><html lang="es"><meta name="viewport" content="width=device-width">
<meta name="color-scheme" content="light dark"><title>Un momento</title>
<style nonce="${nonce}">body{font:1.125rem/1.6 system-ui;max-width:32rem;margin:4rem auto;padding:0 1.25rem}</style>
<body><h1>Un momento</h1>
<p role="status" id="text">Estamos protegiendo el registro. No tienes que hacer nada.</p>
<noscript><p>Para crear tu cuenta, activa JavaScript en el navegador o pide tu acceso en la oficina de la iglesia.</p></noscript>
<script nonce="${nonce}">
(async () => {
  try {
    const encoder = new TextEncoder();
    for (let answer = 0; ; answer++) {
      const hash = await crypto.subtle.digest('SHA-256', encoder.encode('${challenge}.' + answer));
      if (new DataView(hash).getUint32(0) >>> ${32 - DIFFICULTY} === 0) {
        document.cookie = '${COOKIE}=${challenge}.' + answer + '; path=/; max-age=${VALID_MINUTES * 60}; samesite=lax';
        if (!document.cookie.includes('${COOKIE}=')) throw new Error('cookies');
        ${next};
        return;
      }
    }
  } catch (error) {
    document.getElementById('text').textContent =
      'No pudimos continuar. Permite las cookies de esta página o pide tu acceso en la oficina de la iglesia.';
  }
})();
</script></body></html>`);
}

// One connection owns a whole /64 of IPv6, so its last half does not tell people apart.
function network(r) {
    return Buffer.from(r.rawVariables.binary_remote_addr).slice(0, 8).toString('hex');
}

export default { check, ask, network };
