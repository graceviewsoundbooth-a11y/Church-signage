// Invite emails: what they say, the guide attachment, reply-to, failures, and saveUser/reinviteUser sending them.
const vm = require('vm'), fs = require('fs'), crypto = require('crypto');
let settings = [['Setting', 'Value'], ['Church Name', 'Graceview Baptist Church'], ['Owner Email', 'owner@church.org'],
  ['Dashboard Address', 'https://www.graceview.org/signage']];
const sent = []; let quota = 100, mailThrows = false;
const files = { PDF1234567890123456789012345: { mime: 'application/pdf' }, IMG1234567890123456789012345: { mime: 'image/png' } };
const ctx = { console,
  Utilities: { DigestAlgorithm: { SHA_256: 'sha256', MD5: 'md5' }, Charset: { UTF_8: 'utf8' },
    computeDigest: (a, s) => [...crypto.createHash(a).update(String(s)).digest()], base64EncodeWebSafe: b => Buffer.from(b).toString('base64url'),
    formatDate: () => '2026-11-19 10:00', getUuid: () => crypto.randomUUID() },
  CacheService: { getScriptCache: () => ({ get: () => null, put() {}, remove() {} }) },
  LockService: { getScriptLock: () => ({ waitLock() {}, releaseLock() {} }) },
  MailApp: { getRemainingDailyQuota: () => quota, sendEmail: (o) => { if (mailThrows) throw new Error('Service unavailable'); sent.push(o); } },
  DriveApp: { getFileById: (id) => { const f = files[id]; if (!f) throw new Error('No such file'); return { getMimeType: () => f.mime, getBlob: () => ({ name: '', setName(n) { this.name = n; return this; } }) }; } },
  ScriptApp: { getService: () => ({ getUrl: () => 'https://script.google.com/x/exec' }) },
};
vm.createContext(ctx);
vm.runInContext(fs.readFileSync(process.argv[2], 'utf8'), ctx);
const sheet = { getDataRange: () => ({ getDisplayValues: () => settings.map(r => r.slice()) }),
  getRange: (r, c) => ({ setValue: v => { settings[r - 1][c - 1] = String(v); }, setValues() {} }), appendRow: r => settings.push(r.map(String)) };
ctx.sheet_ = () => sheet; ctx.tabSheet_ = () => sheet;
const fresh = () => vm.runInContext('settingsCache_=null;tabMemo_={}', ctx);
const ok = (l, c) => console.log((c ? 'PASS ' : 'FAIL ') + l);
const setS = (k, v) => { const i = settings.findIndex(r => r[0] === k); if (i < 0) settings.push([k, v]); else settings[i][1] = v; fresh(); };

let m = ctx.inviteEmail_('invite', 'Pat Smith', 'Staff', 'https://www.graceview.org/signage?invite=ABC');
ok('invite subject names the church', m.subject === 'You\'re invited to Graceview Baptist Church Signage');
ok('greets by first name, says the role', /Hi Pat,/.test(m.html) && /as a Staff\./.test(m.text));
ok('the button and the plain link both carry the invite link', (m.html.match(/invite=ABC/g) || []).length >= 3 && /invite=ABC/.test(m.text));
ok('says where to sign in, without https://www.', /at graceview\.org\/signage/.test(m.text));
ok('help email falls back to the Owner', /owner@church\.org/.test(m.html));
ok('no guide set: no attachment, no mention of one', m.attachments.length === 0 && !/attached guide/.test(m.html));
ok('"an Admin", not "a Admin"', /as an Admin\./.test(ctx.inviteEmail_('invite', '', 'Admin', 'L').text));
ok('a name with markup is escaped', !/<script>/.test(ctx.inviteEmail_('invite', '<script>x', 'Staff', 'L').html));

setS('Help Email', 'graceviewsoundbooth@gmail.com'); setS('Guide PDF', 'https://drive.google.com/file/d/PDF1234567890123456789012345/view');
m = ctx.inviteEmail_('invite', 'Pat', 'Staff', 'L');
ok('guide PDF attached and mentioned', m.attachments.length === 1 && m.attachments[0].name === 'Graceview Baptist Church Signage guide.pdf' && /attached guide/.test(m.html));
ok('help email from the Church page', /graceviewsoundbooth@gmail\.com/.test(m.html) && !/owner@church/.test(m.html));
setS('Guide PDF', 'https://drive.google.com/file/d/IMG1234567890123456789012345/view');
ok('a guide that isn\'t a PDF is left off', ctx.inviteEmail_('invite', 'Pat', 'Staff', 'L').attachments.length === 0);
setS('Guide PDF', 'https://drive.google.com/file/d/PDF1234567890123456789012345/view');
m = ctx.inviteEmail_('reset', 'Pat', 'Staff', 'L');
ok('a new-link email is about a new password, with no guide', /new sign-in link/.test(m.subject) && /Set a new password/.test(m.html) && m.attachments.length === 0);

let r = ctx.sendInviteEmail_('invite', 'pat@x.org', 'Pat', 'Staff', 'L');
ok('sends to them, from the church name, replies to the help email', r.emailed && sent[0].to === 'pat@x.org' && sent[0].name === 'Graceview Baptist Church Signage' && sent[0].replyTo === 'graceviewsoundbooth@gmail.com' && !!sent[0].htmlBody && !!sent[0].body);
quota = 0; r = ctx.sendInviteEmail_('invite', 'pat@x.org', 'Pat', 'Staff', 'L');
ok('daily limit used up: not sent, says so', !r.emailed && /daily email limit/.test(r.emailError) && sent.length === 1);
quota = 100; mailThrows = true; r = ctx.sendInviteEmail_('invite', 'pat@x.org', 'Pat', 'Staff', 'L');
ok('a mail error never throws: link by hand', !r.emailed && /didn't send/.test(r.emailError));
mailThrows = false;

// saveUser / reinviteUser
const users = []; const logs = [];
ctx.data_ = () => ({ users }); ctx.me_ = () => ({ role: 'Owner', name: 'Owner', email: 'owner@church.org' });
ctx.userRow_ = (d, e) => users.find(u => u.Email === e);
ctx.appendRow_ = (sh, v) => { users.push({ Email: v[0], Name: v[1], Role: v[2], Status: v[5], _row: users.length + 2 }); return users.length + 1; };
ctx.log_ = (me, a, d) => logs.push(a + ': ' + d);
ctx.makeInvite_ = (e) => 'https://www.graceview.org/signage?invite=T-' + e;
ctx.props_ = () => ({ getProperties: () => ({}), deleteProperty() {} });
sent.length = 0;
r = ctx.saveUser({ email: 'Sam@X.org', name: 'Sam', role: 'Staff', sendEmail: true }, 't');
ok('Send invite emails it and still returns the link', r.emailed && r.link === 'https://www.graceview.org/signage?invite=T-sam@x.org' && sent.length === 1 && sent[0].to === 'sam@x.org');
ok('the activity log says it was emailed', logs.some(l => l === 'Invited: sam@x.org as Staff (emailed)'));
r = ctx.saveUser({ email: 'lee@x.org', name: 'Lee', role: 'Staff', sendEmail: false }, 't');
ok('box unticked: link only, nothing sent', !r.emailed && !!r.link && sent.length === 1);
users[0].Status = 'Active';
r = ctx.reinviteUser('sam@x.org', true, 't');
ok('New link for an active person emails a password reset', r.emailed && /new sign-in link/.test(sent[1].subject));
r = ctx.reinviteUser('lee@x.org', true, 't');
ok('New link for someone still invited re-sends the invite', r.emailed && /invited/.test(sent[2].subject));
r = ctx.reinviteUser('lee@x.org', false, 't');
ok('reinvite without sending: link only', !r.emailed && sent.length === 3);

// Church page saves the two settings
ctx.saveChurchSettings({ name: 'G', timeZone: 'America/Chicago', lat: '', lon: '', helpEmail: ' Help@Church.org ', guidePdf: 'https://drive.google.com/file/d/PDF1234567890123456789012345/view' }, 't');
fresh(); const c = ctx.church_();
ok('Church page saves help email and guide', c.helpEmail === 'help@church.org' && /PDF1234/.test(c.guidePdf));
const bad = (o, re, l) => { try { ctx.saveChurchSettings(Object.assign({ name: 'G', timeZone: 'America/Chicago', lat: '', lon: '' }, o), 't'); ok(l, false); } catch (e) { ok(l, re.test(e.message)); } };
bad({ helpEmail: 'not an email' }, /help email/, 'a bad help email is refused');
bad({ guidePdf: 'https://drive.google.com/file/d/IMG1234567890123456789012345/view' }, /PDF/, 'a guide that isn\'t a PDF is refused');
bad({ guidePdf: 'https://drive.google.com/file/d/NOPE1234567890123456789012345/view' }, /PDF/, 'a guide this account can\'t open is refused');
