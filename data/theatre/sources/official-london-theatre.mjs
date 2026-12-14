import { decodeEntities, fetchPage, slugOf, text } from '../html.mjs';

// Covers the West End, where a Black-led show may transfer. Curation drops its copy of any production
// a venue source also lists.
export const source = 'olt';
export const page = 'https://officiallondontheatre.com/shows/';

export function parse(html) {
  const events = [];
  for (const [, json] of html.matchAll(/<script[^>]*application\/ld\+json[^>]*>([\s\S]*?)<\/script>/g)) {
    let data;
    try {
      data = JSON.parse(json);
    } catch {
      continue;
    }
    for (const item of [data].flat()) if (item?.['@type'] === 'TheaterEvent' && item.url) events.push(item);
  }
  return events.map((event) => {
    // One odd event mustn't throw and lose every listing: a relative link is resolved, an unusable one dropped,
    // and a missing name left for curation to warn about.
    let url;
    try {
      url = new URL(event.url, page).href;
    } catch {
      return null;
    }
    return {
      id: `${source}:${slugOf(url)}`,
      source,
      title: event.name ? decodeEntities(event.name) : null,
      credits: null,
      description: text(event.description),
      venue: event.location?.title ? decodeEntities(event.location.title) : null,
      dateText: `${event.startDate ?? ''} – ${event.endDate ?? ''}`,
      // The date part is the listed day; OLT stamps every event with the same arbitrary time.
      startDate: event.startDate?.slice(0, 10) ?? null,
      endDate: event.endDate?.slice(0, 10) ?? null,
      url,
      imageUrl: [event.image].flat()[0] ?? null,
    };
  }).filter(Boolean);
}

export const fetchListings = async () => parse(await fetchPage(page));
