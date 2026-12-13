// Run: node --test data/theatre/
// How a venue page can be misread, one test each: a Royal Court run that marks only its first night with a
// <time> tag being cut to that night (it would look ended the next day and remind on the wrong date), and an
// Almeida image whose src has no query string keeping the 16x10px lazy-load placeholder instead of a usable size.
// And one odd entry losing a whole source: an Official London Theatre event with no name or a relative link, or a
// character code beyond Unicode in any page, throwing out of the parser.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import * as royalCourt from './sources/royal-court.mjs';
import * as almeida from './sources/almeida.mjs';
import * as olt from './sources/official-london-theatre.mjs';
import { decodeEntities } from './html.mjs';

const today = '2026-10-20';

const royalCourtCard = (times) => `
  <div class="c-media c-media--event" onclick="goToUrl('https://royalcourttheatre.com/events/run')">
    <h3 class="c-media__title">A Run</h3>
    <p class="c-media__posttitle">By Someone</p>
    <p class="c-media__datetime">Wed 21 – Sat 24 Oct</p>
    ${times}
    <img class="o-image__img" src="https://cdn.example.org/a.jpg?w=600&s=abc">
  </div>`;

test('a Royal Court run tagged only with its first night keeps the printed end date', () => {
  const [show] = royalCourt.parse(royalCourtCard('<time datetime="2026-10-21T19:30" itemprop="startDate"></time>'), today);
  assert.equal(show.startDate, '2026-10-21');
  assert.equal(show.endDate, '2026-10-24');
});

test('a Royal Court run with both <time> tags uses them', () => {
  const times = '<time datetime="2026-10-21T19:30" itemprop="startDate"></time><time datetime="2026-10-25T19:30" itemprop="endDate"></time>';
  const [show] = royalCourt.parse(royalCourtCard(times), today);
  assert.equal(show.endDate, '2026-10-25');
});

test('a single Royal Court night with no printed range ends on its own date', () => {
  const card = royalCourtCard('<time datetime="2026-10-21T19:30" itemprop="startDate"></time>').replace('Wed 21 – Sat 24 Oct', '');
  const [show] = royalCourt.parse(card, today);
  assert.equal(show.endDate, '2026-10-21');
});

const almeidaCard = (src) => `
  <article class="c-event-card">
    <a class="c-event-card__permalink" href="https://almeida.co.uk/whats-on/a-play/">
      <img class="c-event-card__image" src="${src}">
      <h3 class="c-event-card__title">A Play</h3>
      <p class="c-event-card__daterange">Thu 14 Jan – Sat 13 Mar 2027</p>
    </a>
  </article>`;

test('an Almeida image with a placeholder size query is asked for at a usable size', () => {
  const [show] = almeida.parse(almeidaCard('https://cdn.almeida.co.uk/a.jpg?resize=16%2C10'), today);
  assert.equal(show.imageUrl, 'https://cdn.almeida.co.uk/a.jpg?resize=640%2C400');
});

test('an Almeida image with no query string is asked for at a usable size too', () => {
  const [show] = almeida.parse(almeidaCard('https://cdn.almeida.co.uk/a.jpg'), today);
  assert.equal(show.imageUrl, 'https://cdn.almeida.co.uk/a.jpg?resize=640%2C400');
});

const oltPage = (...events) => events
  .map((e) => `<script type="application/ld+json">${JSON.stringify({ '@type': 'TheaterEvent', ...e })}</script>`).join('\n');
const oltEvent = (fields) => ({ name: 'A Show', url: 'https://officiallondontheatre.com/show/a-show-1/',
  startDate: '2026-11-01T19:30', endDate: '2026-11-30T19:30', location: { title: 'A Theatre' }, ...fields });

test('an Official London Theatre event with no name is kept for curation to skip, without losing the rest', () => {
  const shows = olt.parse(oltPage(oltEvent({ name: undefined, url: 'https://officiallondontheatre.com/show/nameless-2/' }), oltEvent({})));
  assert.deepEqual(shows.map((s) => s.title), [null, 'A Show']);
});

test('an Official London Theatre event with a relative link gets the full link', () => {
  const [show] = olt.parse(oltPage(oltEvent({ url: '/show/relative-3/' })));
  assert.equal(show.url, 'https://officiallondontheatre.com/show/relative-3/');
  assert.equal(show.id, 'olt:relative-3');
});

test('an Official London Theatre event with an unusable link is dropped, not fatal', () => {
  const shows = olt.parse(oltPage(oltEvent({ url: 'http://[bad' }), oltEvent({})));
  assert.deepEqual(shows.map((s) => s.title), ['A Show']);
});

test('a character code beyond Unicode is left as written instead of throwing', () => {
  assert.equal(decodeEntities('A &#x110000; B &#1114112; C &#65;'), 'A &#x110000; B &#1114112; C A');
});
