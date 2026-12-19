# Play Store listing

The text for Driven's Google Play listing, in Canadian English (`en-CA`) and Quebec French
(`fr-CA`). One file per Play Console field:

| File | Play Console field | Limit |
| --- | --- | --- |
| `title.txt` | App name | 30 characters |
| `short-description.txt` | Short description | 80 characters |
| `full-description.txt` | Full description | 4,000 characters |
| `whats-new.txt` | Release notes | 500 characters |

`screenshots.md` is the plan for the eight screenshots.

A unit test (`StoreListingTest`) fails the build if any file goes over its limit, so the
listing can't drift past what Play accepts.

## Rules this listing follows

- Every feature named exists in the app today. When a feature is removed or changed, change
  the listing in the same commit.
- Gas prices are described as what they are: the open file published by the Régie de
  l'énergie du Québec, which can be out of date. Never "official prices" or "live prices",
  and Driven is not affiliated with the Government of Quebec.
- Photo radar sites, the rear-seat check and the driving score are reminders and estimates.
  Nothing in the listing promises safety, fewer tickets or lower insurance.
- "Stays on your phone" is said together with what does leave it: map tiles and a few
  public look-ups. The app's Privacy page has the full list.
- No claim of being the best, the most accurate, or endorsed by anyone.

## Not done yet

- The French text (this listing and the app's own French) was written by the team and has not
  been read by a native Quebec French proofreader.
- No screenshots have been taken; `screenshots.md` is the plan only.
- A privacy policy URL, the content rating questionnaire and the Data safety form are separate
  Play Console steps and are not in this folder.
