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
- Walks, runs and bike rides aren't logged as drives. When only the motion sensors suggested a
  drive, GPS must show car-like movement: 36 km/h held for two readings, 29 km/h for three,
  pulling away the way an engine does, or 1.5 km covered at a car-like average (so a crawl in a
  traffic jam still records, a little later). If the sensors say "bicycle" or "on foot", only 45 km/h
  or more counts. A drive started by your car's Bluetooth skips these extra checks. A bus or a
  ride in someone else's car still looks like a drive; answer **Someone else** when asked.
- On winding roads the distance follows the bend instead of cutting straight across between GPS
  readings. Straight roads and street corners are measured exactly as before.
- **Settings → Tracking → Missed a drive?** explains in plain words what stopped the last drive
  from being recorded (tracking off, a missing permission, battery restrictions, GPS never
  confirming it and why) with a button for the fix, and lists the recent detection events. That
  diary stays on the phone.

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

### I wasn't driving

The phone can't tell a bus, a train, a rideshare or a friend's car from your own. Tap **Not my
car** on the notification and a second one asks what kind of trip it was (**Passenger**,
**Rideshare** or **Bus**; **Train** is on the drive's page). On **All drives**, the crossed-out
bus button in the top bar marks several at once: tick the trips, pick the reason, done. These
trips stay in the list but count towards nothing: not your totals, score, records, fuel economy
or the business logbook. The reason is a label kept on this phone; it isn't part of a backup.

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
- **Hard braking**, when there was any: each hard brake with its time and speeds. They're counted
  once per stop, braking from under 15 km/h is ignored, and so is a single stray GPS reading.
  **Not a hard brake** waves one off (a pothole, a tunnel) and the drive's score is worked out
  again without it.
- **Who was driving?**, with **Me** and **Someone else**.
- Any fill-up logged at a gas station stop on that drive.
- A delete button, for a drive that should not be there at all (a bus ride, say).
- A share button that makes a picture of the drive for sending or posting: the route line on a
  dark card (no map, no street or place names), the distance, the time, the drive score and the
  date. To keep home and work private, about 300 m is cut off both ends of the route before it's
  drawn, and drives too short for that show no route at all.

**Fix this drive.** When a short stop split one journey into two drives, **Join with the drive
before/after** makes them one (same car, up to 45 minutes apart). When two journeys were recorded
as one, **Split at the … stop** cuts it at a stop of two minutes or more. Distance, route, purpose,
tolls and fill-ups carry over. The original drives go to Recently deleted, so to undo, delete the
new drive and restore them.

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
after). That figure is an estimate, not tax advice.

A business drive's page also takes **Tolls** and **Parking**; they're listed on each drive in the
logbook, totalled, and shown on top of the per-km amount.

**Odometer readings.** From 31 December to the end of January the **Garage** tab asks what the
car's odometer says (or tap **Not now**). One reading around New Year closes the old year and
opens the new one, so the logbook shows each car's odometer on 1 January and 31 December and the
kilometres between them. Add or fix readings for any date under **Settings → Your data → Odometer
readings**; the logbook uses the one closest to New Year, from mid-December to the end of January.

**Accountant pack.** **Settings → Your data → Accountant pack** saves one ZIP for this year or
last year with the business logbook, that year's fill-ups and maintenance as spreadsheets, and
the receipt photos of that year's fill-ups, named by date and station.

Each evening (7:30 by default) one notification reminds you when today has drives not marked yet.
Tapping it opens a short list of the last week's unmarked drives with **Business** and
**Personal** buttons, one tap each. **Settings → Drives to sort** changes the time or turns it off.

## Getting started

For the first days the **Drives** tab shows a **Finish setting up** card with a progress bar: name
your car, let Driven run in the background (the battery exemption), pick your car's Bluetooth, log
a first fill-up and sort a first drive. Each line opens the place to do it. The card goes away
when all five are done, or when you tap **Dismiss**.

When your very first automatically recorded drive is saved, one notification tells you its
distance and time; tapping it opens the drive.

**Work-hours autopilot** (**Settings → Work hours**, off by default): set your work days and
hours (say Monday to Friday, 7:00 to 18:00; overnight shifts work too) and drives that start inside
them are marked Business by themselves, all others Personal. Drives you already marked, and drives
someone else drove, are never changed, and any drive can still be changed on its page. Trips added
by hand aren't pre-marked.

**Regular business routes**: once the same trip (same start, same end, same direction) has been
marked Business three times, the **Your data** page offers once to mark it Business by itself from
then on, with the reason you usually type, and to mark the earlier unmarked drives on that route
too. A learned route comes before the work-hours rule, and never changes a drive you marked.

**Logbook check**: before you export, the **Your data** page shows what share of this year's
drives have a purpose, how many business drives have no reason, and which cars used for business
are missing a start-of-year or end-of-year odometer reading. Tap a row to jump to the first one
to fix.

## Regular routes, road trips and phone use

- **Your routes** (Garage → Routes and trips): every route you've driven three times or more
  (same start, same end, same direction) with its usual and shortest door-to-door time. A drive on
  such a route shows **This drive / Usual / Shortest** on its page. Only time is compared, never
  speed, and the wording is neutral: traffic and lights make the difference.
- **Time to leave** (on the Your routes page, off by default): when you leave on the same route at
  about the same time of day, a notification comes 10 minutes before that time on the days you
  usually go, with how long the drive usually takes. At most one a day, none if you're already driving.
- **Road trips** (Garage → Routes and trips): tap **New**, name it and pick the first and last
  day. Every drive in those days is shown on one map with the total distance, driving time, stops
  and fuel cost. **Share a summary** makes a picture (each drive's ends cut off) and a line of text.
  A road trip is only a name and two dates; deleting it leaves its drives alone.
- **Phone use**: during a recorded drive the app counts how often the screen was turned on or
  unlocked while the car was moving (not at a standstill). It needs no permission and sees nothing
  of what's on the screen. The count is on the drive's page; a switch there lets it take up to 10
  points off the score shown with it. Off by default, and the stored score is never changed.

## Optional extras (Settings → Optional extras, all off by default)

- **Business suggestions from my calendar**: turning it on asks for calendar access. A drive that
  overlaps a calendar event, or ends up to 45 minutes before one or starts up to 45 minutes after
  one, shows **A business drive?** on its page with the event's title as the reason. Nothing is
  marked until you tap **Mark Business**. Events are read on the phone when the page opens and are
  never stored or sent; only a reason you accept is saved. **No** is remembered for that drive.
- **Speed-limit check**: after a drive (or with **Check this drive** on an older one) the posted
  limits mapped in OpenStreetMap along the route are compared with the recorded speed, and the
  drive's page shows the estimated time over the mapped limits and how much of the drive had a
  mapped limit. It is not an official record: mapped limits can be wrong, out of date or missing,
  and 10% plus 3 km/h is allowed for GPS error. It never changes the drive's score. A thinned copy
  of the route's coordinates is sent to the Overpass servers; failed lookups are retried later.
- **Automation (Tasker, Assistant)**: other apps can send these broadcasts to the package
  `com.dannylombardo.gpstracker`:
  - `com.dannylombardo.gpstracker.automation.START_DRIVE` starts recording a drive.
  - `com.dannylombardo.gpstracker.automation.STOP_DRIVE` ends the drive being recorded.
  - `com.dannylombardo.gpstracker.automation.MARK_LAST_DRIVE` with the text extra `purpose` set to
    `business` or `personal`, and optionally `reason`, marks your most recent drive.

  Every command must also carry the text extra `token` with the secret token shown under the
  switch in Settings (tap it to copy; **Make a new token** replaces it). Commands with a wrong or
  missing token are ignored and counted there, so another app on the phone can't start or stop
  your drives.

  Driven sends `com.dannylombardo.gpstracker.automation.DRIVE_STARTED` and `…DRIVE_ENDED` when a
  drive starts and ends, for a Tasker "Intent Received" profile. The hooks are one-way: commands
  return nothing and the two announcements carry no data, so another app can't read your drives
  through them. While the switch is off, every command is ignored and nothing is announced.
  In Tasker: Send Intent, Action as above, Extra `token:<your token>`, Package `com.dannylombardo.gpstracker`, Target Broadcast Receiver.

## Crash alert (Settings → Crash alert, off by default)

**Crash alert is a helper, not an emergency service. It can miss crashes and it can go off by
mistake. If you need help, call 911 yourself.**

Turn it on and type a contact's name and phone number. During recorded drives the app then
watches the phone's motion sensor. It reacts only to a hard impact (4 g or more) while GPS showed
the car moving at 25 km/h or more, followed by the car and the phone staying still for the next
20 seconds, so potholes, hard braking and a dropped phone don't set it off.

When that happens, a loud alarm and a 30-second full-screen countdown start, with your last known
location on the screen. **I'm OK** stops it. If the countdown runs out, the phone's own messaging
screen opens with a text to your contact and a map link already filled in (or the dial screen, if
you chose that), and **you** press send. Driven never sends a message, never places a call and
never contacts 911 by itself; it doesn't have the permissions to. **Call 911** on the alert only
opens the dial screen. If the phone was locked or the app closed, Android may show the alert as a
notification to tap instead of a full screen. **Test the alert** in Settings shows what it's like.

It will not catch every crash: low-speed bumps, a crash the car rolls on from, a phone that is
thrown clear or broken, and phones whose sensor can't read hard jolts are all missed.

## Check-engine codes (Garage → Check-engine codes, off by default)

With a cheap Bluetooth ELM327 adapter in the car's OBD2 port, Driven can read the trouble codes
the car has stored, the pending ones, and whether the check-engine light is on. Pair the adapter
in the phone's Bluetooth settings first, turn the switch on, pick the adapter and tap **Read codes
now**. Each code is shown with a short plain meaning for about 120 common generic P0 codes (in
English and French); other codes are only placed in a family or called manufacturer-specific,
because their meaning depends on the make. Each car keeps a history of its readings on the phone.

It only reads. It does not clear codes, and it does not diagnose or repair: a code names the
system that reported a problem, not the part to replace. It uses the Nearby devices permission
the app already has, asked for on that page if it wasn't given, and needs no location or scan.

## Weekly overview

The **Drives** tab shows one week at a time, Monday to Sunday, with the arrows stepping back
through earlier weeks: kilometres driven, a bar for each day, number of drives, time behind the
wheel, average and top speed, money spent on fuel and litres bought. Below it are that week's
drives, grouped by day, each with a small outline of its route.

Every Monday morning (8:00, local time) a notification sums up the week before, like
**Last week: 312 km, 9 drives, $58 on fuel**. Only your own drives count, fuel is left out for a
week without fill-ups, and nothing is sent for a week without drives. Tap it to open the app.
Turn it off in **Settings → Notifications → Weekly summary**.

## Searching your drives

**All drives** (the **See all** link on the Drives tab) has a search field and filter chips at the
top. Type a place (the names the app shows for your drives, like "Home → Work", or the places a
hand-typed trip went between), a word from a business reason, or a car's name; case and accents
don't matter, and the app's own label words are found in either language ("work" finds "Vers Travail",
"maison" finds "Home"). The chips narrow it further: dates (this week, this month, the last 30 days, this
year, or any days picked on a calendar), **Business**, **Personal** or **Unsorted** (your drives
not marked yet), and, when every car's drives are listed, a car. The matching drives replace the
week-by-week list, with how many there are and how far they add up to. **Clear**, or Back, shows
everything again.

## Quick Settings tile and shortcuts

- **Quick Settings tile**: add the **Drive** tile from the phone's Quick Settings edit screen. It
  lights up while a drive is being recorded; tap it to start a drive, or to end the one going.
  Android doesn't let an app in the background switch location tracking on, so the tap opens the
  app, which starts or ends the drive straight away. Without location access, the app opens on
  the Drives tab to ask for it.
- **App icon shortcuts**: long-press the app icon for **Start/end drive**, **Snap the pump** (a new
  fill-up with the camera already open on the pump's display) and **Add fill-up**.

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

**Scan pump display** at the top of a new fill-up reads the pump's screen from a photo (camera
or gallery) and fills in the litres and the price per litre. The text is read on the phone with
Google's ML Kit (the recognition model comes with Google Play services, which may still be
setting it up the very first time); the photo and its text are never uploaded. ML Kit does send
Google anonymous usage and diagnostic data (phone model, Android version, the app's name and
version, speed and error codes), as Google's
[ML Kit data disclosure](https://developers.google.com/ml-kit/android-data-disclosure) describes,
and there's no switch to turn that off. It understands English, French
and bilingual labels (SALE/VENTE, LITRES, PRICE/PRIX, ¢/L or $/L), prices in cents or dollars,
and decimal points the photo lost on seven-segment digits, and it skips the pump number and
octane. Litres × price has to come to the total within 2%; if one figure is missing or doesn't
fit, it's worked out from the other two and the panel says so. Nothing is saved on its own: the
filled fields are marked **Read from photo — check** until you edit or save them, and if nothing
reliable is found the fields stay empty. The photo is kept as the receipt unless you untick
**Keep photo as receipt**.

If a tank's L/100km is more than 35% off the car's usual (after three measured tanks), the Fuel
tab says **A fill-up looks off**. Open it and tap **It was a part fill** or **Missed one before**;
a missed fill-up makes L/100km start counting again from that fill-up instead of giving a wrong
number. Every logged fill-up also has a **Missed a fill-up before this** switch.

Each fill-up has a **Fuel** grade (Regular, Mid, Premium, Diesel); a new one starts with the
grade the car got last time. **Garage → Fuel → Plan** ranks the stations and grades you've used by
what they really cost per 100 km in that car: each full-tank stretch is credited to the full tank
that started it, at the price paid there, once a station or grade has 100 km of driving.

A drive's page has **Split the fuel**: pick how many people were in the car and it shows each
share of that drive's fuel (its kilometres at the car's real L/100km and the last price paid,
rounded up to the cent), with **Share** to send everyone the sum.

Each fill-up can keep a photo of its receipt: in the fill-up form, **Choose photo** picks one
from the gallery (Android's photo picker, no storage permission needed) and **Take photo** opens
the camera. The photo is shrunk to 1600 pixels on its long side and saved in the app's private
storage. The form shows a thumbnail; tap it to see the receipt full screen and pinch to zoom.
**Remove receipt** deletes the photo, and so does deleting the fill-up for good (a fill-up in
Recently deleted keeps its photo until then). **Receipt photos are not in the backup file**: the
backup copies the app's tables, not images, so a restored fill-up shows that its photo isn't on
the phone.

If a car's last two full-tank readings are both at least 10% worse than that car's own usual for
the same time of year (the same months in earlier data, or its overall middle value when there
isn't a year of history yet), its Garage page shows a card with cheap things to check first: tire
pressure, air filter, spark plugs, oxygen sensor. **Dismiss** hides it until a later tank is still bad.

Once a car has at least two full-tank readings in winter (December to March) and two in summer
(June to September), the **Fuel plan** page shows its **winter fuel penalty**: both real L/100km
figures, the extra litres and dollars in a typical winter month, and why cold weather does it.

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

## Gas prices nearby (Quebec)

In Quebec, the **Fuel** tab lists the stations within 10 km of where the car was last parked,
cheapest first for the fuel your car takes, with **Updated HH:MM**. The prices come from the open
file the Régie de l'énergie publishes (regieessencequebec.ca). Driven is not affiliated with the
Government of Quebec, and prices may have changed since the file was made.

- Your phone downloads the file straight from the Régie, only while a fuel screen is open and at
  most once an hour (an unchanged file isn't downloaded again). Your location is never sent: the
  same file is downloaded by everyone and the nearby stations are worked out on the phone.
- Prices more than 3 hours old are greyed with a note; more than a day old, they're hidden.
- A new fill-up logged at a listed station starts with that station's posted price. Check it
  against the pump; it can be changed like any other field.
- **Fill now or wait?** Under the list, a hint says whether today's price looks low, usual or high
  next to the last week's (the prices this phone saw on the days you opened the Fuel tab; until
  there are three such days, what you paid on recent fill-ups), and whether a cheaper station is
  worth the detour on a usual fill once the extra driving is counted. It's a hint from past
  prices, never a forecast.
- **Settings → Gas prices nearby** turns it off.

### Prices shared by drivers

Off by default (**Settings → Prices shared by drivers**). With it on, a price another driver
reported shows under a station's Régie price as "Reported by a driver 2 h ago: 157.9¢", and tapping
a station lets you report the price you see there, after a short set of terms the first time. The
Régie's list stays the main source.

- A report is the station (from the Régie's public list), the fuel grade, the price and the time.
  Nothing about you: no account, no sign-in, no device id, not your location or your drives.
- Every phone downloads the same list of recent reports, at most once an hour and only while the
  Fuel tab is open, so the request doesn't say where you are.
- Reports are ignored and deleted after 7 days, can't be edited or removed from the app, and are
  checked for a plausible price on the phone and again on the server (`firestore.rules`).
- They're kept in Google's Firestore database in Montréal. The app talks to it directly, without
  any Firebase or Google SDK inside the app: no analytics, crash reporting or advertising id.

**Building it yourself:** shared prices need the project's `google-services.json`, which is not in
this repository. Without it the app builds and runs normally and the feature doesn't appear. With
your own Firebase project, put its `google-services.json` in `app/` (it's git-ignored) and publish
`firestore.rules`.

## Snow-removal reminder

On the Garage's **Parked here** card, **Snow removal reminder** takes the day and time the
operation starts on that street, read off the orange signs or the city's notice, and reminds you
30 minutes, 1 hour or 2 hours before. If the car moves first (a newer drive ends), the reminder is
dropped by itself. The app does not look the operation up: Montréal's snow-removal data is only
given out against a token requested from the city, and nothing a phone could read was found for
other cities, so the time is yours to enter. The reminder can arrive a few minutes late when the
phone is asleep.

## Photo radar sites (Quebec)

Off by default. **Settings → Photo radar sites** marks, on a drive's map, the fixed photo radar and
red-light camera sites the drive passed (violet dots, with their descriptions under the map).
**Heads-up while driving**, a second switch, sends a notification when a drive being recorded comes
within about 600 m of one. The sites come from the list the ministère des Transports et de la
Mobilité durable publishes on Données Québec (CC BY 4.0); Driven is not affiliated with the
Government of Quebec.

- The phone downloads the list itself from the ministry's public map service, only from a drive's
  page or when the switch is turned on, about once a week. Nothing about you is sent. If the
  server refuses, the app stops asking.
- Only the permanent, signposted sites are used. The list's mobile radar zones are left out, the
  list can be incomplete or out of date, and the heads-up doesn't know which direction a site
  watches, so it's a reminder to check your speed and nothing more.

## What will a trip cost?

**What will a trip cost?** on the Fuel tab: search a destination and the road distance from where
the car was last parked is priced at your car's real L/100km and the price you last paid, one way
or round trip. It uses the same OpenStreetMap search and router as trips added by hand, and needs
two full-tank fill-ups first so there's a real L/100km to go on.

## Fuel gauge and range

The **Garage** shows a virtual fuel gauge: about how many litres are left and how far that goes,
worked out from your last full fill-up, the tank's size and your real L/100km since (partial
fill-ups are added back in). It turns red under 15% of a tank. The tank size comes from the car's
spec sheet; if it isn't there, the Garage asks for it once. It's an estimate, and the car's own
gauge has the final say.

## Rear-seat check

**Settings → Rear-seat check** (off by default) sends a notification when a drive ends, to check
the back seat for a child, a pet or anything left behind. It's only a reminder: it comes when the
app decides the drive has ended, which can be a few minutes after you park, and not at all if the
drive wasn't recorded. Never rely on it.
## Privacy and deleting everything

**Settings → Privacy & delete everything** says plainly what the app keeps (drives and routes,
fill-ups, cars, places, maintenance, racing) with a count of each, that it all lives only on this
phone plus the backups you chose to save, which permissions are in use and why, and the few things
that leave the phone. **Delete everything** asks you to type DELETE, then wipes every database,
setting and file of the app, turns off automatic backup and closes the app, which then opens like
a fresh install. Backup files you saved yourself are not deleted.

## Importing from other apps

**Settings → Your data → Import from another app** reads a CSV file exported by another app, or
any spreadsheet saved as CSV. The app guesses whose file it is and which column is which from the
column titles, and shows how many drives or fill-ups it will add before saving anything. You can
change the source, the units (kilometres or miles, litres or US gallons), whether dates are day
first, and which column feeds each field; that's how a spreadsheet of your own is matched up.
Anything already in the app is skipped (a drive starting within two minutes with the same
distance; a fill-up within twelve hours with the same litres). Imported drives come in as trips
added by hand: they have no route, and are marked as driven by you.

The column layouts below were written from each app's documented export, not tested against real
exported files, so treat all four as best effort and check the preview:

- **MileIQ** (drives): `START_DATE*`, `END_DATE*`, `CATEGORY*`, `START*`, `STOP*`, `MILES*`, `PURPOSE`, `NOTES`; miles, month-first dates.
- **Driversnote** (drives): `Date`, `Start time`, `End time`, `From`, `To`, `Distance (km)` or miles, `Purpose`, `Note`.
- **Fuelly** (fill-ups): `fuelup_date`, `gallons` or `litres`, `price` (per gallon or litre), `partial_fuelup`, `brand`.
- **Drivvo** (fill-ups): the `##Refuelling` part of its file: `Date`, `Volume`, `Price / L`, `Total cost`, `Full tank`, `Gas station`.

## Open-format export and bookkeeping files

Also under **Your data**:

- **Export everything** saves one ZIP with every database table as a CSV file (as stored: metric,
  times in milliseconds since 1970 UTC) and each recorded drive's route as a GPX track. It can be
  read without Driven. Receipt photos aren't in it; the backup has those.
- **QuickBooks mileage** saves a year's business drives in the trip layout QuickBooks' mileage
  import reads, which is the one MileIQ exports (`START_DATE*`, `END_DATE*`, `CATEGORY*`, `START*`,
  `STOP*`, `MILES*`, `MILES_VALUE`, `PARKING`, `TOLLS`, `TOTAL`, `VEHICLE`, `PURPOSE`, `NOTES`,
  dates as MM/DD/YYYY HH:mm). The distance is in kilometres in Canada, with a note in each row,
  and in miles elsewhere when miles are picked.
- **Wave expenses** saves `Date`, `Description`, `Amount` for Wave's transaction import: one
  expense line per business drive, valued at the CRA per-km rate, plus its tolls and parking.

Both bookkeeping files are best effort: neither tool publishes a fixed format, so check the first
import before relying on it.

## Motorcycles, snowmobiles and ATVs

On the **Cars** page, a car's ⋮ menu sets what it is: **Car or truck**, **Motorcycle**,
**Snowmobile** or **ATV or side-by-side**. That changes its icon there and what upkeep it starts
with: a motorcycle gets its chain instead of tire rotation, cabin filter and wipers; a snowmobile
gets its track, ski runners and chaincase oil and no tire or brake jobs; an ATV gets air filter
cleaning and a driveline check. The winter tire reminder only shows for cars and trucks. Pick the
type before opening the vehicle's upkeep page for the first time: a list already started isn't
changed. Drives, fill-ups and fuel economy work the same for every type.

## Units and currency

**Settings → Units and currency** switches every screen between kilometres with L/100km, miles
with mpg (US gallons), and miles with mpg (UK gallons, fuel still in litres), and sets the currency
sign ($, €, £, ₺, CHF or your own). Only the display changes: everything is stored in metric and
money is never converted. That includes what you type (a fill-up in gallons and price per gallon
with US units, a hand-typed trip and the odometer in miles), the live dash, the PDF report, the
recap and the notifications. The business logbook stays in kilometres in Canada, with a note saying so, because
that's what the CRA asks for; in other regions it follows the unit picked.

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

## Where did I park?

The **Garage** tab shows a **Parked here** card with where your car's latest drive ended, on the
same map as a drive's page, when the drive ended, and a **Directions** button that opens Google
Maps (or the browser) with directions back to it. Tap the map to open that drive. The card is
hidden while a drive is being recorded and once the last drive ended more than 3 days ago. Trips
added by hand and drives marked **Not my car** don't move the spot.

## Owning it: lease, true cost, glovebox

At the bottom of the **Garage** tab, per car:

- **Lease kilometres**: enter the lease's start and end, the yearly allowance and the fee per extra
  km. It shows how far over or under an even pace you are, where you'll finish at the pace so far,
  the overage bill that would bring, and the km a day that would land exactly on the allowance.
- **True cost**: add insurance, registration, car payments, parking, washes, tickets and other
  costs, one-off or every month. With fuel from your fill-ups and maintenance from the upkeep log
  it gives the cost per month and per km over the last 12 months.
- **Glovebox**: insurer, policy number and renewal date, registration and driver's licence expiry,
  the roadside assistance number, and photos of the papers (stored like receipt photos: private,
  and not in the backup file). You're reminded 30 days and 7 days before each date.

## Electric cars, tires, driving income, drivers

Also at the bottom of the **Garage** tab:

- **Energy and charging**: say what powers each car (gas, diesel, hybrid, plug-in hybrid,
  electric). Electric and plug-in cars log charges here (kWh, cost, home or public, full or
  part) and get their real kWh/100km, measured between two charges to full, the cost per km and
  the share charged at home. Set your **home electricity rate** and home charges are priced for
  you. Once there's a measured stretch in winter (December to March) and in summer (June to
  September), the two are compared. A plug-in hybrid logs fill-ups too; its kWh/100km is over all
  its driving. Charging counts as fuel in **True cost** and **Driving income**, and an electric
  car is never asked about gas station stops. The Fuel tab, the fuel budget and a drive's fuel
  cost still only know about fill-ups.
- **Tire sets**: name each set (winter, all-season). The set on the car gathers that car's
  kilometres; **Put on the car** banks the other set's and ticks off the seasonal tire swap in
  Upkeep. Add tread depth readings (the km left before 1.6 mm shows after two readings), the DOT
  date and where the set is stored.
- **Driving income**: enter what you earned and from which platform. For this month, last month
  or the year it shows income, the business share of fuel, charging and other costs (business km
  over all km), the profit, and profit per km and per hour of drives marked Business.
- **Drivers**: name the other people who drive your cars. On a drive marked **Someone else**,
  pick who it was; each driver's kilometres, drives and time are totalled. Your own totals and
  the business logbook still only count your drives.

## Selling the car, recalls, a driver's weekly summary

- **History report** (**Settings → Your data → Selling the car**): a PDF for a buyer with the
  car, its odometer history, the maintenance done and its real fuel economy. It's built from
  totals and dates only: no places, routes, single drives, costs or plate. It says plainly that
  it's the owner's own record, not a certified vehicle history.
- **Recall check** (**Garage → Recall check**, off until you turn it on): asks Transport Canada's
  public Vehicle Recalls Database which recalls are listed for the car's make, model and year,
  at most once a day per car, and tells you when a new one appears. Only the make, model and
  year are sent, with a User-Agent that says it's this app. If the database refuses the app, it
  stops asking. The app is not Transport Canada and this is not an official notice: the list is
  for the model year, not your own car, and can't tell whether a recall was already repaired, so
  confirm with a dealer.
- **A driver's weekly summary** (**Garage → Drivers**, tap a named driver): their week's
  kilometres, drives, time, driving score, hard brakes and time over 120 km/h, to share as text
  or as a picture if they choose to. Totals only, no places or times; nothing is sent on its own
  and there is no live tracking.

Charging now counts in the Fuel tab's month total and against the fuel budget, a logged charge
can be changed by tapping it, and a plug-in hybrid's kWh/100km is worked out over its electric
kilometres once you enter its gas-only L/100km (none is shown before that). The backup file
also carries each car's whole-car budget, the warranty list and each car's vehicle type.

## Pro plan (built, switched off)

The groundwork for a paid plan is in the code but dormant: `ProConfig.ENABLED` in
`pro/Entitlement.kt` is `false`, so nothing is locked, no price is shown and today's users see no
change. There is no purchase code at all; `ProBilling` in `pro/Pro.kt` marks where Google Play
Billing would plug in, and until it does the paywall's buttons are disabled.

What's decided and encoded (and tested in `EntitlementTest`): free keeps unlimited logging, fuel,
2 cars, backups and the business logbook for the last 30 days; Pro is C$5.99 a month, C$49.99 a
year after a 14-day trial, or C$99.99 once; anyone who installed before Pro launches is a
founding member with everything free for life; and the price someone subscribes at never rises
for them. The app records its first-install date now (and carries it in the backup file) so
founding members can be recognised. The paywall shows the free plan first and closes in one tap.

## Fleet: sharing business logbooks

For a small business with a few drivers, with no server and no accounts. **Garage → Fleet**:

- **A driver** types their name, ticks the sign-off and taps **Share 2026**. That makes one file
  with their business drives for the year (date and times, vehicle, from and to as the logbook
  prints them, reason, km, tolls, parking) and each vehicle's odometer readings. No routes and no
  personal drives. They send it with whatever app they choose.
- **The owner or bookkeeper** taps **Import a logbook file** for each file received. The page
  shows totals per driver and per vehicle and what to check: two drives in the same vehicle at
  the same time, days no file covers, missing odometer readings and business drives without a
  reason. **Combined export** saves everything as one CSV or PDF.

Imported files are kept apart from the owner's own drives, can be deleted one by one, and are
not in the backup file. The file format is versioned and every file is checked on import; one
that was edited after signing is refused. The sign-off is the driver's own statement and the
check only catches accidental damage or edits: it is not a digital signature.

## Report a problem

If the app crashes, it saves a short report on the phone: the error, the app version, the
Android version and the phone model (no drives or places). The newest five are kept.
**Settings → Report a problem** shows when the last crash happened, **Send report** hands it
to the share sheet so you choose where it goes (email, a chat), and **Clear** deletes the
reports. Nothing is sent anywhere on its own.

## Driving insights

Worked out on the phone from what the app already records; nothing new is stored.

- **Score trend and tip** (Stats tab, under the driving score): the average score for each of
  the last 8 weeks (Monday to Sunday, weighted by distance), whether it's going up or down, and
  one tip aimed at whatever cost the most points over the last four weeks: hard braking, hard
  launches, time over 120 km/h, or night driving.
- **Safe-driving streak** (Stats tab): smooth days in a row. A day counts when every scored drive
  you drove that day scored 80 or more. Days without driving (or with only drives too short to
  score) don't break or extend it. One rough day per Monday-to-Sunday week is forgiven by a
  **freeze**, but only while there's a streak to protect. Shows the current and best streak and
  this week day by day.
- **Your gas prices** (Garage → Fuel → Plan): what a litre cost you each month (litre-weighted),
  the change on the month before, and the station that has been cheapest for you, once fill-ups
  at two or more named stations have been logged. Per car, since cars can take different grades.
- **CO₂** (Garage tab, and one line on each drive's page): litres burned are the drive's km times
  the car's real L/100km (the full-tank stretch the drive was in, else the car's average), at
  2.31 kg of CO₂ a litre of gasoline or 2.68 for diesel (diesel when the spec sheet's engine says
  so, like "TDI" or "diesel"). Drives in a car with no L/100km yet are left out, and the card
  says how many.
- **Winter tires** (Garage tab): Quebec requires winter tires from December 1 to March 15. A card
  reminds you to book the swap from October 15 to November 30, and that you can swap back from
  March 16 to April 30. **×** hides it until the next season; **Garage → Upkeep → Winter tire
  reminder** turns it off. It is only a card in the app: no notification is scheduled.

## Look and feel

The app follows Material 3 in light and dark mode. **Settings > Theme & layout** picks a colour
theme, fonts, text size, a layout (tab bar, card style, corners, spacing) and the designs of the
main cards; **Wallpaper colours** (Android 12 and up) matches the app to your wallpaper, headline
card included.

Every colour theme is built from one seed colour into a full tonal scheme: pages and cards are
quiet, near-neutral surfaces, and the theme colour is kept for emphasis (buttons, the selected
tab, the headline card). Dark mode uses a near-black page with each card level a step lighter, or
true black with **Pure black**. Text pairings are checked in the unit tests to meet 4.5:1
contrast in every theme, and the faintest text is nudged until it does. Numbers use same-width
digits so they don't jiggle as they change, cards grow and shrink smoothly, and the back gesture
previews where it leads on Android 13 and up.

## Racing extras

On the **Racing** tab, on top of the performance meter and lap timer:

- **Your own figures** (Live): add any speed range in km/h or mph (0-130, 50-80, or 90-0 for a
  stop) or any distance in m, ft or miles. They're timed from each run's saved speed trace, so
  they also appear on runs already saved, and a range can be timed on the move with **Time it**.
- **Personal bests board** (Data): per car, the best of every figure and the best lap at every
  track, each with a consistency score from the last 5 results (100 is identical every time).
  When a run beats an earlier time in the same car, the live timer shows a **New personal best**
  banner.
- **Compare runs** (a run's page): pick a figure and up to two other runs that have it. The runs
  are lined up from the figure's start and drawn as speed against time and against distance,
  with each one's gap to the quickest at the finish, in seconds and metres.
- **Export** (a run's or lap session's page): CSV (time, speed, g, distance) and GPX (time,
  position, speed) through the system file picker. Positions are kept from this version on, in
  small files beside the racing database, so older runs export to CSV only. These path files
  are not part of the backup file yet.
- **Haptics** (live timer): a light tick as the timer stages (stopped, then ready) and on each
  lap, and a firm buzz when a launch is detected, on a best lap and on a new personal best.
  They follow the phone's touch-feedback setting.

## Tracks, cards and summaries

- **Track library** (Racing → Track): ICAR Mirabel, Calabogie, Sanair, Circuit Mont-Tremblant and
  Circuit Gilles-Villeneuve come with the app (`assets/tracks/quebec.json`). Starting lap timing
  within 3 km of one picks it by itself; one of your own saved tracks nearby is picked first.
  The bundled start/finish lines are approximate and unverified: check them on your first visit
  and use **Set line** at the track to correct one. They have no sector splits yet; add them
  on site with **Add split**.
- **Verified run card** (a run's page): **Share card** makes a picture with the time, car, slope,
  rollout, GPS accuracy, update rate and date. No map or location is on it.
- **Car card** (Garage tab): plate, VIN, tire size, oil grade and capacity and wiper sizes in one
  tap, offline, with **Share as text**. The extra details are kept on the phone and are not in
  the backup file yet.
- **On this day** (Garage tab): on days when you drove a year (or more) ago, a card shows that
  day's longest drive and opens it. With less than a year of drives it uses a month ago.
- **Insurance-ready summary** (Settings → Your data → Export & backup): a one-page PDF for the
  chosen period with km driven, share of driving at night, hard brakes per 100 km and average
  score. It has no routes, places or addresses.

## First run, widgets and money

- **First run**: after the welcome, a sample plays by itself before anything is asked for: a drive
  logging its route and kilometres, what it cost in fuel, and the Garage counting down an oil
  change. Then each permission (Location, Physical activity, Location all the time) gets its own
  screen saying in plain words what it's for, with **Not now** on each and **Skip** throughout.
- **Widgets**: two small ones beside the Garage widget. **This week** shows kilometres, drives and
  fuel spend; **Fuel** shows the active car's real L/100km and its last fill-up.
- **Whole-car budget** (Garage → Fuel → Plan): a monthly budget per car covering fuel, upkeep and
  its other expenses, with this month's spend against it. **Set aside for what's coming** spreads
  known costs over the months until they're due: upkeep jobs at what they cost last time, and
  yearly insurance or registration a year after the last bill.
- **Warranty & coverage** (Garage → Upkeep): per car, items that end on a date, at an odometer
  reading, or whichever comes first, counting down against the car's odometer. A reminder goes
  out 30 days or 1,500 km before one ends and once when it has ended (with maintenance reminders
  on). Kept on the phone; not in the backup file yet.
- **Before you buy** (Garage tab): type a car's price, cash/loan/lease terms, insurance, yearly
  distance, fuel type and consumption (started from your own car's numbers) to see its real cost
  a month and per km, next to what your current car has cost. An estimate, not financial advice.

## Where you've driven, and accessibility

- **Heatmap** (Garage tab → **Where you've driven**): a map of every road in your recorded drives,
  blue where you've been once and red where you drive all the time, for the last 30 days, 3
  months, year or all time. It is worked out on the phone from your own routes and nothing is
  uploaded (the map tiles under it are the usual OpenFreeMap ones). **Share as a picture** makes
  an image of just the lines, with no map or street names; it only leaves the phone if you tap it.
- **Accessibility**: section and page titles are headings for TalkBack, figures read together
  with their labels, canvas charts say what they show, onboarding reads its step number, and
  buttons grow with large font sizes instead of clipping.

## English and French

The app is in English and in Quebec French. It follows the phone's language, or you can pick
one for Driven alone in Settings > Language (Phone, English, Français). On Android 13 and
newer the same choice also appears in the phone's own settings, under the app's language.

Numbers, dates and money follow the language: French shows "12,1 L/100 km" and "1,50 $".
Files made for other programs (CSV, GPX, the QuickBooks and Wave files, backups) keep the
same neutral format in both languages, so they open the same way everywhere. The accountant
pack's README.txt is the one exception: it is a note for a person, so it is written in the app's language.

For developers: English text is in `res/values/strings*.xml` and French in `res/values-fr`.
`StringsParityTest` fails when a string has no French, when the two don't have the same
placeholders, or when a French string is just the English one copied over. Android 10 to 12
have no per-app language, so there the app applies the pick itself (`AppLanguage`), to
screens, notifications and widgets alike; `AppLanguageOlderPhonesTest` covers that path.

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

## Tests that open the screens

`./gradlew testDebugUnitTest` also opens the app's screens, with no phone or emulator
(Robolectric). `ScreenSmokeTest` walks onboarding, the four tabs, every page that opens over
them, every Garage and Racing page and the Garage's dialogs, scrolling each list to its end. It
does this five times: with no data and with a year of sample data, in light and dark, at the
normal and the largest font size, and once more in French at the largest font size (French
runs longer than English). It fails if any screen crashes, and adds about two minutes.

It checks that screens can be drawn, not how they look. The map can't load there, so maps are
replaced by an empty box: the pages around a map are covered, the map itself is not.

The Play Store listing lives in `store/` (English and Quebec French); `StoreListingTest` keeps
each field inside Google Play's length limits.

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
