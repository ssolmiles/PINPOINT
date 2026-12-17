// Onboarding (design 01–04), Start (05) and the Exit confirmation (06).
import { html, render, ic, chip, confirmDialog, infoDialog } from '../core.js';
import { t } from '../i18n.js';
import { go, brandbar, mapPreview, langToggle, wireLang } from './shared.js';
import { LOGO } from '../icons.js';

const HAZARD_MARKERS = [['red', 70, 46], ['orange', 300, 64], ['amber', 226, 30], ['green', 170, 76]];

function agreementDialog() {
  infoDialog(t('userAgreement'), html`
    <p>${t('agreeIntro')}</p>
    <h4>${t('agreeResponsibly')}</h4><p>${t('agreeResponsiblyBody')}</p>
    <h4>${t('privacyPolicy')}</h4><p>${t('agreePrivacyBody')}</p>
    <h4>${t('agreeRecords')}</h4><p>${t('agreeRecordsBody')}</p>
    <h4>${t('agreeYours')}</h4><p>${t('agreeYoursBody')}</p>`);
}

/** Sentence with clickable "User Agreement" and "Privacy Policy" links. */
export function agreementText(key) {
  const link = (k) => html`<button type="button" class="inline-link" data-agreement>${t(k)}</button>`;
  return t(key).split(/(\{agreement\}|\{privacy\})/).map((p) =>
    p === '{agreement}' ? link('userAgreement') : p === '{privacy}' ? link('privacyPolicy') : p);
}
export function wireAgreement(root) {
  root.querySelectorAll('[data-agreement]').forEach((b) => b.addEventListener('click', agreementDialog));
}

const slideCards = {
  1: () => html`<div class="intro-card">
      ${mapPreview({ markers: HAZARD_MARKERS, area: t('areaLabel') })}
      <p class="eyebrow" style="margin-top:22px">${t('commonHazards')}</p>
      <div class="chips" style="margin-top:10px">${['ROAD', 'DRAINAGE', 'STREETLIGHT', 'OBSTRUCTION', 'MANHOLE', 'SIDEWALK']
        .map((c) => html`<span class="chip plain">${t('cat_' + c)}</span>`)}</div></div>`,
  2: () => html`<div class="intro-card">
      ${mapPreview({ cls: 'tall', inner: html`<span class="drop-target"><span>${ic('pin', 28)}</span></span>` })}
      <div class="place-row">${ic('pin', 24, 'style="color:var(--accent)"')}<div><strong>PACITA AVE</strong><span>Brgy. Landayan · San Pedro, Laguna</span></div></div></div>`,
  3: () => html`<div class="intro-card" style="padding:20px">
      <p class="eyebrow">${t('reportStatus')}</p>
      <p class="h17" style="margin-top:8px">${t('reportToResolution')}</p>
      <div class="status-table">
        ${chip('pending', t('pending'))}<span class="muted">${t('forReview')}</span>
        ${chip('orange', t('unresolved'))}<span class="muted">${t('openUnderWeek')}</span>
        ${chip('red', t('longUnresolved'))}<span class="muted">${t('openLonger')}</span>
        ${chip('amber', t('inProgress'))}<span class="muted">${t('beingWorkedOn')}</span>
        ${chip('green', t('resolved'))}<span class="muted">${t('closed')}</span>
      </div>
      <p class="fine" style="margin:22px 0 0">${t('notColorAlone')}</p></div>`,
};

export function introView(root, { params }) {
  const n = Math.min(3, Math.max(1, Number(params.n) || 1));
  const draw = () => {
    render(root, html`<main class="page no-nav gradient">
      ${brandbar(html`<a class="skip" href="#/welcome">${t('skip')}</a>`)}
      <section class="intro" aria-live="polite">
        <p class="eyebrow">${t('slideEyebrow' + n)}</p>
        <h1 class="display pre">${t('slideTitle' + n)}</h1>
        <p class="lead">${t('slideBody' + n)}</p>
      </section>
      ${slideCards[n]()}
      <div class="dots" aria-label="${t('slideOf', { n })}">${[1, 2, 3].map((i) => html`<span class="${i === n ? 'on' : ''}"></span>`)}</div>
      <a class="btn btn-primary" href="${n < 3 ? `#/intro/${n + 1}` : '#/welcome'}">${n < 3 ? t('next') : t('getStarted')}</a>
      ${n > 1 ? html`<a class="link block" href="#/intro/${n - 1}">${t('back')}</a>` : ''}
    </main>`);
  };
  draw();
  // Swipe between slides.
  let x0 = null;
  root.addEventListener('pointerdown', (e) => { x0 = e.clientX; });
  root.addEventListener('pointerup', (e) => {
    if (x0 === null) return;
    const dx = e.clientX - x0;
    x0 = null;
    if (Math.abs(dx) < 60) return;
    if (dx < 0) go(n < 3 ? `#/intro/${n + 1}` : '#/welcome');
    else if (n > 1) go(`#/intro/${n - 1}`);
  });
}

export function welcomeView(root) {
  localStorage.setItem('pp-intro', 'seen');
  const draw = () => {
    render(root, html`<main class="page no-nav">
      ${brandbar(langToggle())}
      <section class="intro">
        <p class="eyebrow">${t('areaUpper')}</p>
        <h1 class="title pre" style="margin-top:8px">${t('welcomeTitle')}</h1>
        <p class="lead">${t('welcomeLead')}</p>
      </section>
      <div class="intro-card" style="margin-top:44px">
        ${mapPreview({ markers: [['red', 70, 46], ['amber', 226, 30], ['green', 170, 81]], area: t('areaLabel'), cls: '' })}
        <h2 class="pre" style="margin:24px 0 0;font-size:24px;line-height:30px;font-weight:700;color:var(--heading)">${t('helpBarangay')}</h2>
        <p style="margin:12px 0 22px;font-size:14px;line-height:21px;color:var(--muted)">${t('helpBarangayBody')}</p>
        <a class="btn btn-primary btn-md" href="#/login">${t('viewReports')}</a>
        <a class="btn btn-secondary btn-sm" style="margin-top:8px" href="#/login">${t('navDrop')}</a>
      </div>
      <a class="link block mt-lg" href="#/start">${t('continueToStart')}</a>
    </main>`);
    wireLang(root, draw);
  };
  draw();
}

export function startView(root, { query }) {
  localStorage.setItem('pp-intro', 'seen');
  const draw = () => {
    render(root, html`<main class="page no-nav gradient">
      ${brandbar(langToggle())}
      <div style="margin-top:16px">${mapPreview({ markers: [['red', 70, 46], ['amber', 226, 30], ['green', 170, 109]], area: t('areaUpper'), cls: 'framed' })}</div>
      ${query.out ? html`<p class="eyebrow" style="margin-top:20px">${t('loggedOutNote')}</p>` : ''}
      <h1 class="display" style="margin-top:20px;line-height:52px">${t('startTitle')}</h1>
      <p class="lead" style="font-size:16px;margin-top:16px">${t('startLead')}</p>
      <div class="btn-stack" style="margin-top:28px">
        <a class="btn btn-primary" href="#/login">${t('logIn')}</a>
        <a class="btn btn-secondary" href="#/register">${t('createAccount')}</a>
      </div>
      <div class="row between" style="margin-top:12px">
        <a class="link small" href="#/forgot">${t('forgotPassword')}</a>
        <button class="link small muted" type="button" id="exit">${t('exit')}</button>
      </div>
      <p class="fine" style="margin-top:20px">${agreementText('startAgreement')}</p>
    </main>`);
    wireLang(root, draw);
    wireAgreement(root);
    root.querySelector('#exit').addEventListener('click', async () => {
      const yes = await confirmDialog({ title: t('exitTitle'), body: t('exitBody'), confirm: t('exit'), cancel: t('stay') });
      if (yes) go('#/bye');
    });
  };
  draw();
}


/** Exit ends here (QA): a web page cannot close the tab the user opened, so it says the tab is safe to close. */
export function byeView(root) {
  render(root, html`<main class="page no-nav gradient fill center-page">
    <div class="success logo-ring"><img src="${LOGO}" alt=""></div>
    <h1 class="title center" style="margin-top:20px">${t('byeTitle')}</h1>
    <p class="lead center">${t('byeLead')}</p>
    <a class="btn btn-secondary" style="margin-top:32px" href="#/start">${t('byeBack')}</a>
  </main>`);
}
