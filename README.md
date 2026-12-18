# Driven

A personal Android app that logs every drive automatically, with no account or server.
All data stays in an on-device database.

## How drive tracking works

- Android's activity recognition (the low-power motion sensors) reports when you get into
  a vehicle. Only then does the app start a foreground service and turn on GPS.
- GPS fixes are filtered (inaccurate fixes, jitter while stopped, impossible jumps) and summed
  into the trip distance. The route points are saved with the trip.
- The drive ends 3 minutes after Android reports you left the vehicle, or after 10 minutes
  without moving if that report never comes. You can also end it from the notification.
- While a drive records, its notification shows the distance, the time so far, the current speed
  (or **stopped**) and the average and top speed, with an **End drive** button. It's only redrawn
  when a number visibly changes, at most every 5 seconds, to spare the battery.
- Trips under 500 m are dropped as false starts.

### Keeping tracking alive on Samsung, Xiaomi and similar phones

Many phones stop apps running in the background to save battery, and then drives simply aren't
noticed. When automatic tracking is on and the phone still optimises Driven's battery use, the
**Drives** tab shows **Keep drive tracking running**: tap **Allow** and pick **Allow** (or
**Unrestricted**) in the system screen. **Settings → Tracking → Battery use** shows the current
state and opens the same screen. GPS still only runs during a drive, so this costs no extra battery.

## After a drive

When a drive ends, a notification asks **Were you driving?** Tap **Me** or **Someone else**.
Drives marked as someone else's stay in the list but are left out of your totals. If you
ignore the question, the drive counts as yours; you can answer (or change your answer) any
time on the drive's page. Tapping the notification itself opens that page.

## A drive's page

Tap any drive to open its page:

- The route on a sharp vector map in a clean Google-Maps-like style, light and dark (MapLibre with
  OpenFreeMap tiles from OpenStreetMap data, no account or API key), with green and red dots where it
  started and ended. Tap the map to open it full screen and pan or zoom. Map tiles are only downloaded while
  the map is on screen, and are cached on the phone.
- Distance, start and end time, and duration.
- Average speed (distance over the whole time from start to end, stops included), top speed (the
  highest GPS speed held across two readings in a row, so a single glitchy reading doesn't count),
  time moving and time stopped, and the average while moving.
- A speed-over-time chart, which drops to zero at each stop.
- **Who was driving?**, with **Me** and **Someone else**.
- Any fill-up logged at a gas station stop on that drive.
- A delete button, for a drive that should not be there at all (a bus ride, say).

## Trips added by hand

For a drive the phone didn't record (someone else had the car, say), tap **+** on the **Drives**
tab or **Add a trip the phone missed** under today's drives.

- Search where it left from and where it went. Search uses Photon (OpenStreetMap data, no API
  key); saved places from the Garage and places from earlier hand-typed trips are offered first.
- The road distance and usual time come from the public OSRM router (also OpenStreetMap, no key).
  The kilometres can be changed, and **Round trip** doubles them for there and back.
- Pick when it left, the car, and **Me** or **Someone else** (the default). The usual rules apply:
  someone else's trips are kept and show in Everyone's driving but stay out of your own totals.
- The trip's page shows the planned route, the place names and an **Edit trip** button. It has no
  speed trace, and its times are an estimate.
- Only what's typed into search and the two picked places' coordinates leave the phone.

## Business logbook (for taxes)

Each drive's page has **Business or personal?**. Pick **Business** and type the reason (a client,
a site, an errand); it saves by itself. Drives left unmarked count as personal, so nothing is
claimed by accident, and only drives you drove (not someone else's) can be business.

**Settings → Your data → Business logbook** saves a spreadsheet for this year or last year with
what the Canada Revenue Agency asks for: every business drive's date, times, car, where it
started and ended (your named places, or coordinates), the reason and the kilometres, then each
car's total kilometres for the year and its business share. It also shows what the business
kilometres come to at the CRA's per-km allowance rates (73¢ for the first 5,000 km in 2026, 67¢
after). That figure is an estimate, not tax advice. Add each car's odometer reading at the start
and end of the year yourself.

**Work-hours autopilot** (**Settings → Work hours**, off by default): set your work days and
hours (say Monday to Friday, 7:00 to 18:00; overnight shifts work too) and drives that start inside
them are marked Business by themselves, all others Personal. Drives you already marked, and drives
someone else drove, are never changed, and any drive can still be changed on its page. Trips added
by hand aren't pre-marked.

## Weekly overview

The **Drives** tab shows one week at a time, Monday to Sunday, with the arrows stepping back
through earlier weeks: kilometres driven, a bar for each day, number of drives, time behind the
wheel, average and top speed, money spent on fuel and litres bought. Below it are that week's
drives, grouped by day, each with a small outline of its route.

## Fill-ups and real L/100km

When a drive ends, the app looks at where the car sat still (the end of the drive, plus any
pause of two minutes or more along the way) and asks OpenStreetMap's public Overpass API
whether any of those spots is a gas station. Only those coordinates are sent, once per drive,
with no account or key. If one matches, a notification asks **Filled up at …?**; tap it to
enter the litres and the price per litre. When the main Overpass server is busy, a second public
server (overpass.kumi.systems) is tried. If neither answers, or there's no signal at the pump, the
stops are kept on the phone (up to 20 drives, for a week) and checked again at the end of the next
drive and when you open the app, so the prompt still comes, just later. No prompt is shown if you
already logged a fill-up around that time. You can turn this off on the **Fuel** tab, and
**Add fill-up** logs one by hand (with a date and time picker) if a stop is missed.

Consumption is measured full tank to full tank: the litres it takes to fill right up again,
plus any part fills in between, divided by the distance of your drives since the previous full
tank. Drives marked as someone else's are left out of that distance. The first full tank only
starts the count, so the number appears after your second full fill-up. The **Fuel** tab shows
the overall average and every fill-up by month, and each fill-up shows the L/100km of the stretch
it closed. Tap a fill-up to edit or delete it.

If a car's last two full-tank readings are both at least 10% worse than that car's own usual for
the same time of year (the same months in earlier data, or its overall middle value when there
isn't a year of history yet), its Garage page shows a card with cheap things to check first: tire
pressure, air filter, spark plugs, oxygen sensor. **Dismiss** hides it until a later tank is still bad.

## Ratings

Copies installed from Google Play may show Google's rating card right after a good moment: a new
personal record on the Hall of fame, closing a recap on its last card, or the first real L/100km.
Never in the first 3 days, before 10 logged drives, or more than once in 90 days.

## Backup

**Settings → Export & backup** saves everything (drives with their routes,
fill-ups, cars, the garage and racing data) to one file, and restores it on a new phone.

- **Save a backup file** saves one now, wherever you choose.
- **Automatic weekly backup**: tap **Turn on** and pick a folder once (a Google Drive folder keeps
  a copy off the phone). The first backup is saved straight away, then one every week, named like
  `driven-auto-backup-2026-12-17-093000.json`. Only the newest four automatic backups are kept;
  older ones are deleted, and files you saved yourself are never touched. The page shows the last
  automatic backup's time and has **Back up now**. If the folder is deleted, its storage removed or
  access lost, the page says so and a notification asks you to pick a folder again.
- **Restore from a backup** replaces everything on the phone with the file's contents.

## Privacy and deleting everything

**Settings → Privacy & delete everything** says plainly what the app keeps (drives and routes,
fill-ups, cars, places, maintenance, racing) with a count of each, that it all lives only on this
phone plus the backups you chose to save, which permissions are in use and why, and the few things
that leave the phone. **Delete everything** asks you to type DELETE, then wipes every database,
setting and file of the app, turns off automatic backup and closes the app, which then opens like
a fresh install. Backup files you saved yourself are not deleted.

## Cars

Every drive and fill-up belongs to a car. The app starts with one car, **My car**, which holds
everything recorded before cars existed; rename it and add more from the chips under each
tab's title (**Add a car**, or **Cars** once there are several). The cars page shows each car's
all-time kilometres, drives, L/100km and fuel spend, plus all cars together.

- One car is used for new drives. Pick it on the **Drives** tab (**Drives go to …**) or on the
  cars page; switching it while a drive is recording moves that drive too. A drive's page has a
  **Which car?** picker to move it afterwards.
- The chips switch both tabs between **All cars** (totals across every car, with a split of the
  week's kilometres per car) and one car on its own.
- L/100km is always worked out per car, from only that car's fill-ups and drives. A fill-up from
  a gas station notification goes to the car of the drive that stopped there.
- Deleting a car asks whether to move its drives and fill-ups to another car or delete them. The
  last car can't be deleted.

The app follows the phone's light or dark mode.

## Installing

**[Download the latest APK](https://github.com/dannylombardo/GPS_Tracker/releases/latest/download/gps-tracker.apk)**
on an Android phone (10 or newer). No GitHub account is needed. Open the downloaded file to
install it: Android will ask you to allow installs from your browser or file manager, and Play
Protect may warn that the app isn't from the Play Store (tap **More details → Install anyway**).

Every merge to `main` rebuilds the APK and replaces it on the
[latest release](https://github.com/dannylombardo/GPS_Tracker/releases/latest), so the link above
always gets the newest version. To update, download and install it again. Every released APK is
signed with the same private release key, kept in the repo's GitHub secrets (never in the code),
so newer builds install over older ones without losing data.

The published APK is a release build (code and resources shrunk, phone CPUs only), about a fifth
the size of the old debug build.

Pull request builds aren't released. Their APK is attached to the workflow run under
**Actions → Android build → Artifacts → gps-tracker-debug-apk**, which needs a GitHub sign-in
and downloads as a zip.

On first launch, walk through the three setup steps and pick **Allow all the time** for location,
then turn on **Track drives automatically**. **Start a drive now** records a drive by hand,
which is handy for testing.

## Building locally

Open the project in Android Studio, or run `./gradlew assembleDebug` with the Android SDK installed.
The debug build also includes the x86_64 map library, so it runs on the Android emulator.

To build a release APK signed with the real key, set `DRIVEN_KEYSTORE_FILE`,
`DRIVEN_KEYSTORE_PASSWORD`, `DRIVEN_KEY_ALIAS` and `DRIVEN_KEY_PASSWORD` (in
`~/.gradle/gradle.properties` or as environment variables) and run `./gradlew assembleRelease`.
Without them, `assembleRelease` signs with your local debug key, which is fine for testing.

### Release key setup (once)

1. Make a key: `keytool -genkeypair -v -keystore driven-release.jks -alias driven -keyalg RSA -keysize 4096 -validity 10000`.
   Keep the file and its passwords somewhere safe and private: losing them means no more updates.
2. In GitHub, open **Settings → Secrets and variables → Actions** and add `DRIVEN_KEYSTORE_BASE64`
   (the output of `base64 -w0 driven-release.jks`), `DRIVEN_KEYSTORE_PASSWORD`, `DRIVEN_KEY_ALIAS`
   and `DRIVEN_KEY_PASSWORD`.
3. Phones that installed an APK signed with the old, public debug key can't update to one signed
   with the new key. Back up from the app first (Settings → Your data), uninstall, install the new APK,
   then restore.
