// Log In (design 07–09), Create Account (10–13), Created Account (14) and Forgot Password (15–17).
import { html, render, ic, post, put, onSubmit, toast, $ } from '../core.js';
import { LOGO } from '../icons.js';
import { t, getLang, errorText } from '../i18n.js';
import { state, go, topbar, wireBack, applyTheme, applyLang, placeFields, homeHash } from './shared.js';
import { agreementText, wireAgreement } from './start.js';

const field = (name, label, attrs, hint = '') => html`<div class="field" data-field="${name}">
  <label class="label" for="${name}">${label}</label>
  <input class="input" id="${name}" name="${name}" ${attrs}>${hint ? html`<div class="hint">${hint}</div>` : ''}</div>`;

/** Password with show/hide and a live checklist of the rule (QA: the rule was hard to meet blindly). */
const passwordField = (label, placeholder, autocomplete, rule) => html`<div class="field" data-field="password">
  <label class="label" for="password">${label}</label>
  <div class="input-wrap">
    <input class="input" id="password" name="password" type="password" placeholder="${placeholder}" autocomplete="${autocomplete}"
      maxlength="64" ${rule ? html`aria-describedby="pw-rule"` : ''}>
    <button class="in-btn" type="button" data-reveal aria-label="${t('showPassword')}">${ic('eye', 22)}</button>
  </div>${rule ? html`<ul class="hint pw-rule" id="pw-rule"></ul>` : ''}</div>`;

// Password rule (QA, Josh): 8+ characters, an uppercase and a lowercase letter, a number and one of ! @ # $ % & * _ - + /
const PW_SYMBOLS = '!@#$%&*_-+/';
const PW_RULES = [
  ['pwRuleLength', (v) => v.length >= 8],
  ['pwRuleUpper', (v) => /\p{Lu}/u.test(v)],
  ['pwRuleLower', (v) => /\p{Ll}/u.test(v)],
  ['pwRuleNumber', (v) => /\d/.test(v)],
  ['pwRuleSymbol', (v) => [...v].some((c) => PW_SYMBOLS.includes(c))],
];

function wirePassword(root) {
  root.querySelectorAll('[data-reveal]').forEach((b) => b.addEventListener('click', () => {
    const input = b.parentElement.querySelector('input');
    const show = input.type === 'password';
    input.type = show ? 'text' : 'password';
    render(b, ic(show ? 'eyeOff' : 'eye', 22));
    b.setAttribute('aria-label', t(show ? 'hidePassword' : 'showPassword'));
  }));
  const rule = $('#pw-rule', root);
  if (!rule) return;
  const input = $('#password', root);
  const draw = () => {
    const v = input.value;
    render(rule, PW_RULES.map(([key, test]) => {
      const ok = test(v);
      return html`<li class="${ok ? 'ok' : ''}">${ic(ok ? 'check' : 'info', 14)}<span>${t(key)}</span><span class="sr-only">${ok ? t('ruleMet') : t('ruleNotMet')}</span></li>`;
    }));
  };
  input.addEventListener('input', draw);
  draw();
}

const note = (key) => html`<div class="note" data-msg>${ic('lock', 22)}<span class="pre">${t(key)}</span></div>`;

export function loginView(root) {
  render(root, html`<main class="page no-nav gradient fill auth">
    ${topbar('#/start')}
    <div class="auth-head"><h1 class="title">${t('welcomeBack')}</h1><p class="lead">${t('welcomeLead')}</p></div>
    <form novalidate class="fill grow auth-form">
      ${field('email', t('email'), html`type="email" placeholder="you@example.com" autocomplete="email" maxlength="120"`)}
      ${passwordField(t('password'), t('passwordPh'), 'current-password')}
      ${note('loginNote')}
      <button class="btn btn-primary" type="submit">${t('logIn')}</button>
      <a class="link block" style="font-size:15px;margin-top:8px" href="#/forgot">${t('forgotPassword')}</a>
      <div class="push" style="margin-top:auto;padding-top:40px">
        <p class="center small muted" style="margin:0 0 10px">${t('newTo')}</p>
        <a class="btn btn-secondary" href="#/register">${t('createAccount')}</a>
      </div>
    </form>
  </main>`);
  wireBack(root);
  wirePassword(root);
  onSubmit($('form', root), async (f) => {
    const res = await post('/api/auth/login', { email: f.email.value, password: f.password.value });
    state.user = res.user;
    // Keep the language picked on Start, so the app does not switch language after logging in.
    const chosen = getLang();
    if (localStorage.getItem('pp-lang') && res.user.language !== chosen) {
      state.user = { ...(await put('/api/account/settings', { language: chosen })).user, unread: res.user.unread };
    }
    applyTheme();
    applyLang();
    go(homeHash());
  });
}

export function registerView(root) {
  render(root, html`<main class="page no-nav gradient auth">
    ${topbar('#/start')}
    <div class="auth-head"><h1 class="title">${t('joinTitle')}</h1><p class="lead">${t('joinLead')}</p></div>
    <form novalidate class="auth-form">
      ${field('displayName', t('displayName'), html`type="text" placeholder="${t('displayNamePh')}" autocomplete="name" maxlength="40"
        autocapitalize="words" aria-describedby="display-hint"`, html`<span id="display-hint">${t('displayNameRule')}</span>`)}
      ${field('username', t('username'), html`type="text" placeholder="${t('usernamePh')}" autocomplete="username" maxlength="20"
        autocapitalize="off" spellcheck="false" aria-describedby="username-hint"`, html`<span id="username-hint">${t('usernameRule')}</span>`)}
      ${field('email', t('email'), html`type="email" placeholder="you@example.com" autocomplete="email" maxlength="120"`)}
      ${placeFields({ label: t('address'), streetPh: t('streetPhExample'), autocomplete: 'address-line1' })}
      <p class="hint" style="margin:-8px 0 16px">${t('streetRule')}</p>
      ${passwordField(t('password'), t('createPasswordPh'), 'new-password', true)}
      ${note('addressNote')}
      <button class="btn btn-primary" type="submit">${t('createAccount')}</button>
      <p class="fine center" style="margin:18px 0 8px">${agreementText('registerTerms')}</p>
      <p class="center small" style="margin:0"><span class="muted">${t('haveAccount')}</span> <a class="inline-link" href="#/login">${t('logIn')}</a></p>
    </form>
  </main>`);
  wireBack(root);
  wirePassword(root);
  wireAgreement(root);
  onSubmit($('form', root), async (f) => {
    await post('/api/auth/register', {
      displayName: f.displayName.value, username: f.username.value, email: f.email.value, street: f.street.value, barangay: f.barangay.value,
      password: f.password.value, language: getLang(),
    });
    go('#/created');
  });
}

export function createdView(root) {
  render(root, html`<main class="page no-nav gradient fill auth">
    ${topbar('#/start')}
    <div class="success logo-ring" style="margin-top:56px"><img src="${LOGO}" alt=""></div>
    <p class="eyebrow center">${t('accountReady')}</p>
    <h1 class="title center" style="margin-top:14px;font-size:30px;line-height:42px">${t('createdTitle')}</h1>
    <p class="lead center pre" style="margin-top:22px">${t('createdLead')}</p>
    <a class="btn btn-primary push" href="#/start">${t('backToStart')}</a>
  </main>`);
  wireBack(root);
}

/** Forgot Password: email -> 6-digit code -> new password. */
export function forgotView(root) {
  let email = '';
  let code = '';

  const screen = (step, title, lead, fields, submit, extra = '') => {
    render(root, html`<main class="page no-nav gradient fill auth">
      ${topbar('#/login')}
      <section class="auth-head" style="margin-bottom:40px">
        <p class="eyebrow">${t('stepOf', { n: step, total: 3 })}</p>
        <h1 class="title" style="margin-top:8px">${title}</h1>
        <p class="lead">${lead}</p>
      </section>
      <form novalidate class="grow auth-form" style="display:flex;flex-direction:column">
        <span data-msg hidden></span>
        ${fields}${extra}
        <div class="push" style="margin-top:auto;padding-top:32px">
          <button class="btn btn-primary" type="submit">${submit}</button>
          <a class="link block" href="#/login">${t('backToLogin')}</a>
        </div>
      </form>
    </main>`);
    wireBack(root);
    const form = $('form', root);
    form.querySelector('input').focus();
    return form;
  };

  function stepEmail() {
    const form = screen(1, t('forgotTitle'), t('forgotLead'),
      field('email', t('email'), html`type="email" placeholder="you@example.com" autocomplete="email" value="${email}"`), t('sendCode'));
    onSubmit(form, async (f) => {
      await post('/api/auth/forgot', { email: f.email.value });
      email = f.email.value.trim();
      stepCode();
    });
  }

  function stepCode() {
    const form = screen(2, t('codeTitle'), t('codeLead', { email }),
      field('code', t('code'), html`inputmode="numeric" autocomplete="one-time-code" maxlength="6" placeholder="${t('codePh')}"`),
      t('verifyCode'), html`<button class="link block small" type="button" id="other-email">${t('differentEmail')}</button>
        ${state.config.mailConfigured ? '' : html`<p class="fine center">${t('devMailNote')}</p>`}`);
    $('#other-email', root).addEventListener('click', stepEmail);
    onSubmit(form, async (f) => {
      await post('/api/auth/verify-code', { email, code: f.code.value });
      code = f.code.value.trim();
      stepPassword();
    });
  }

  function stepPassword() {
    const form = screen(3, t('newPasswordTitle'), t('newPasswordLead'),
      passwordField(t('newPassword'), t('createPasswordPh'), 'new-password', true), t('savePassword'));
    wirePassword(root);
    onSubmit(form, async (f) => {
      try {
        await post('/api/auth/reset', { email, code, password: f.password.value });
      } catch (err) {
        if (err.field === 'code') { toast(errorText(err.error), 'error'); stepEmail(); return; }
        throw err;
      }
      toast(t('passwordSaved'));
      go('#/login');
    });
  }

  stepEmail();
}
