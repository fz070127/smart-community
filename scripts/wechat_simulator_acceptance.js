// Native WeChat simulator acceptance.
//
// Prerequisites (the automator SDK is intentionally not committed):
//   npm install --prefix .tools/wechat miniprogram-automator
//   powershell -File scripts/prepare_simulator_project.ps1
// then open that copy in the devtools with the service port on:
//   cli auto --project target/miniprogram-acceptance --auto-port 9420
const fs = require('node:fs');
const assert = require('node:assert/strict');
fs.mkdirSync('target', { recursive: true });
const sdk = require('../.tools/wechat/node_modules/miniprogram-automator');
const sessions = JSON.parse(fs.readFileSync('target/acceptance-sessions.json', 'utf8'));
const keys = ['token', 'roleCode', 'username', 'realName', 'profileCompleted', 'communityId', 'houseId'];
const pause = ms => new Promise(r => setTimeout(r, ms));
const checks = [];

/** Wait until the page data satisfies pred, so we never read a half-applied render. */
async function settle(page, pred, label) {
  let last = null;
  for (let i = 0; i < 100; i++) {
    last = await page.data();
    if (pred(last)) return last;
    await pause(150);
  }
  throw new Error('Settle timeout: ' + label + ' last=' + JSON.stringify({
    tab: last && last.tab, loading: last && last.loading, saving: last && last.saving,
    error: last && last.error, notice: last && last.notice
  }));
}
async function idle(page, label) {
  const d = await settle(page, x => !x.loading && !x.saving, label);
  assert.equal(d.error || '', '', label + ' reported: ' + d.error);
  return d;
}
async function tapText(page, text, selector = 'button') {
  for (const button of await page.$$(selector)) {
    if ((await button.text()).trim() === text) {
      await button.tap();
      await pause(150);
      return true;
    }
  }
  return false;
}
async function tapTextOrFail(page, text, selector = 'button') {
  if (!await tapText(page, text, selector)) throw new Error('Button unavailable: ' + text);
}
async function selectTab(page, index) {
  const buttons = await page.$$('.service-tabs button');
  await buttons[index].tap();
  return settle(page, x => x.tab === index && !x.loading && !x.saving, 'tab ' + index);
}

(async () => {
  const mini = await sdk.connect({ wsEndpoint: 'ws://127.0.0.1:9420' });
  const old = {};
  try {
    assert.equal(await mini.evaluate(() => require('utils/config.js').baseUrl), 'http://127.0.0.1:18080',
      'Refuse to test a production backend');
    for (const key of keys) {
      old[key] = await mini.callWxMethod('getStorageSync', 'resident:' + key);
      await mini.callWxMethod('removeStorageSync', 'resident:' + key);
    }

    let page = await mini.reLaunch('/pages/login/index');
    await pause(600);
    const inputs = await page.$$('input');
    await inputs[0].input(sessions.resident.username);
    await inputs[1].input('GradAdminReset!2026');
    await tapTextOrFail(page, '登录');
    for (let i = 0; i < 60; i++) {
      const current = await mini.currentPage();
      if (current.path === 'pages/home/index') { page = current; break; }
      await pause(200);
    }
    assert.equal((await mini.currentPage()).path, 'pages/home/index');
    checks.push('native simulator account login and home navigation');

    page = await mini.navigateTo('/pages/services/index');
    await idle(page, 'services init');
    for (let tab = 0; tab < 8; tab++) {
      const data = await selectTab(page, tab);
      assert.equal(data.tab, tab);
    }
    checks.push('all eight native service tabs render and load');

    await selectTab(page, 1);
    const description = '模拟器原生提交验收' + Date.now();
    await (await page.$('textarea')).input(description);
    await tapTextOrFail(page, '提交');
    await settle(page, x => (x.rows || []).some(r => r.description === description), 'repair row');
    checks.push('native repair input and submit');

    const response = await fetch('http://127.0.0.1:18080/api/property/bills', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: 'Bearer ' + sessions.property.token,
        'X-Community-Id': String(sessions.property.communityId)
      },
      body: JSON.stringify({ houseId: sessions.resident.houseId, feeType: '模拟器虚拟缴费' + Date.now(), money: 4, yearMonth: '2026-10' })
    });
    const result = await response.json();
    assert.equal(result.code, 200, JSON.stringify(result));
    const bill = result.data;

    let data = await selectTab(page, 3);
    assert.equal((data.rows || [])[0].id, bill, 'the new bill should be listed first');

    // The automator's native().confirmModal() is a no-op in this devtools build, so the
    // modal-driven flows are driven by the documented wx API mock instead.
    await mini.mockWxMethod('showModal', { confirm: true, cancel: false });
    const before = (data.payments || []).length;
    await tapTextOrFail(page, '虚拟缴费', '.card button');
    data = await settle(page, x => (x.payments || []).some(p => p.billId === bill), 'virtual payment');
    assert.equal(data.error || '', '');
    const receipt = data.payments.find(p => p.billId === bill);
    assert.equal(receipt.method, 'VIRTUAL');
    assert.equal(receipt.amount, 4);
    assert.ok(data.payments.length > before);
    checks.push('native virtual payment and receipt');
    await mini.screenshot({ path: 'target/wechat-simulator-payment.png' });

    data = await selectTab(page, 5);
    const unread = (data.rows || []).find(r => !r.readAt);
    assert.ok(unread, 'the virtual payment should raise an unread notification');
    assert.ok(await tapText(page, '标记已读', '.card button'), 'unread message should offer a read action');
    data = await settle(page, x => (x.rows || []).some(r => r.id === unread.id && r.readAt), 'message read');
    assert.equal(data.error || '', '');
    checks.push('native message read action');
    await mini.screenshot({ path: 'target/wechat-simulator-messages.png' });

    fs.writeFileSync('target/wechat-simulator-results.json',
      JSON.stringify({ passed: checks.length, checks, backend: 'independent test instance' }, null, 2));
    console.log(checks.length + ' native WeChat simulator scenario groups passed.');
  } finally {
    try { await mini.restoreWxMethod('showModal'); } catch {}
    for (const key of Object.keys(old)) {
      if (old[key] === undefined || old[key] === '') await mini.callWxMethod('removeStorageSync', 'resident:' + key);
      else await mini.callWxMethod('setStorageSync', 'resident:' + key, old[key]);
    }
    mini.disconnect();
  }
})().catch(e => { console.error(e.stack); process.exitCode = 1; });
setTimeout(() => { console.error('Native simulator test timed out'); process.exit(2); }, 120000).unref();
