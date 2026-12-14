"""Prints the test shows.json that e2e/theatre.sh (Android) and e2e/ios.sh serve, dated from today so every
run sees the same sections. "On now" and "Later" are Likely to watch picks; "Opening soon" is untagged at its
own venue (for the venue filter); the West End listing is untagged with an `olt:` ID, so the filter groups it
under "West End & other"; "Ended" must never show. "Later" has both reminders still ahead of it."""
import datetime
import json

today = datetime.date.today()


def day(n):
    return (today + datetime.timedelta(days=n)).isoformat()


def show(id, title, venue, start, end, likely=False):
    entry = {"id": id, "title": title, "venue": venue, "startDate": start, "endDate": end,
             "url": "https://example.org/e2e/" + id.split(":")[1]}
    if likely:
        entry.update(note="E2E note for " + title, likelyToWatch=True)
    return entry


print(json.dumps({
    "generatedAt": datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="milliseconds").replace("+00:00", "Z"),
    "shows": [
        show("e2e:ended", "E2E Ended", "E2E Playhouse", day(-30), day(-1), likely=True),
        show("e2e:on-now", "E2E On Now", "E2E Playhouse (Main House)", day(-5), day(20), likely=True),
        show("e2e:soon", "E2E Opening Soon", "E2E Studio", day(10), day(40)),
        show("olt:e2e-west-end", "E2E West End", "E2E West End House", day(15), day(45)),
        show("e2e:later", "E2E Later", "E2E Playhouse", day(60), day(90), likely=True),
    ],
}))
