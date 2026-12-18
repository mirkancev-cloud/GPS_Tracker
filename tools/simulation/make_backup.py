#!/usr/bin/env python3
"""
Builds a realistic Driven backup file for testing on the emulator (Settings > Your data > Restore).

Six weeks of driving around Laval and Montreal in two cars: weekday commutes, business visits
to clients (marked Business with a reason), weekend errands, a few drives someone else made or
that weren't in your car, one trip typed in by hand, full-tank and part fill-ups, maintenance.
Routes follow real roads (OSRM), sampled every 5 s with realistic speed and GPS accuracy.
All names and places are test data, not anyone's real life.

Also writes expected.json: the numbers the app should show, so a test can compare.

Usage: python3 make_backup.py OUT_DIR [--end 2026-12-17]
"""
import json
import math
import random
import sys
import urllib.request
from datetime import date, datetime, time, timedelta
from zoneinfo import ZoneInfo

ZONE = ZoneInfo("America/Toronto")
rng = random.Random(42)  # same data every run

PLACES = {
    "home": ("Home (test)", 45.5445, -73.7470, "HOME"),
    "work": ("Office (test)", 45.5017, -73.5673, "WORK"),
    "client_boisbriand": ("Client: Boisbriand (test)", 45.6130, -73.8390, "OTHER"),
    "client_longueuil": ("Client: Longueuil (test)", 45.5310, -73.5180, "OTHER"),
    "client_terrebonne": ("Client: Terrebonne (test)", 45.7000, -73.6470, "OTHER"),
    "mall": ("Carrefour Laval area", 45.5702, -73.7519, "OTHER"),
    "gym": ("Gym (test)", 45.5590, -73.7150, "OTHER"),
    "station": ("Gas station (test)", 45.5560, -73.7320, "OTHER"),
}
CARS = [(1, "BMW 428i", 9.6), (2, "Civic", 7.1)]  # id, name, real L/100km
_route_cache = {}


def osrm(a, b):
    key = (a, b)
    if key in _route_cache:
        return _route_cache[key]
    (_, lat1, lon1, _), (_, lat2, lon2, _) = PLACES[a], PLACES[b]
    url = (f"https://router.project-osrm.org/route/v1/driving/{lon1},{lat1};{lon2},{lat2}"
           "?overview=full&geometries=geojson&annotations=duration,distance")
    with urllib.request.urlopen(url, timeout=30) as r:
        route = json.load(r)["routes"][0]
    coords = route["geometry"]["coordinates"]
    leg = route["legs"][0]["annotation"]
    _route_cache[key] = (coords, leg["distance"], leg["duration"])
    return _route_cache[key]


def haversine(lat1, lon1, lat2, lon2):
    r = 6371008.8
    p1, p2 = math.radians(lat1), math.radians(lat2)
    h = math.sin((p2 - p1) / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(math.radians(lon2 - lon1) / 2) ** 2
    return 2 * r * math.asin(math.sqrt(h))


def sample(a, b, start_ms, traffic):
    """Fixes every 5 s along the real route; traffic > 1 means slower than OSRM's estimate."""
    coords, dists, durs = osrm(a, b)
    segs = []
    t = 0.0
    for i, (d, s) in enumerate(zip(dists, durs)):
        s = max(s * traffic * rng.uniform(0.9, 1.15), 0.5)
        segs.append((t, t + s, coords[i], coords[i + 1], d / s))
        t += s
    total = t
    fixes, k, now = [], 0, 0.0
    while now <= total:
        while k < len(segs) - 1 and segs[k][1] < now:
            k += 1
        t0, t1, (lo0, la0), (lo1, la1), v = segs[k]
        f = 0 if t1 == t0 else min(max((now - t0) / (t1 - t0), 0), 1)
        acc = rng.uniform(3.5, 12.0)
        jitter = acc / 111_000 * 0.35
        fixes.append({
            "time": start_ms + int(now * 1000),
            "latitude": la0 + (la1 - la0) * f + rng.gauss(0, jitter),
            "longitude": lo0 + (lo1 - lo0) * f + rng.gauss(0, jitter),
            "accuracyMeters": round(acc, 1),
            "speedMetersPerSecond": round(max(v * rng.uniform(0.93, 1.07), 0), 2),
        })
        now += 5
    dist = sum(haversine(fixes[i]["latitude"], fixes[i]["longitude"], fixes[i + 1]["latitude"], fixes[i + 1]["longitude"])
               for i in range(len(fixes) - 1))
    return fixes, sum(dists), dist, start_ms + int(total * 1000)


def ms(d, hh, mm):
    return int(datetime.combine(d, time(hh, mm), ZONE).timestamp() * 1000)


def main():
    out = sys.argv[1]
    end = date.fromisoformat(sys.argv[sys.argv.index("--end") + 1]) if "--end" in sys.argv else date(2026, 12, 17)
    start = end - timedelta(days=41)
    trips, points, fuel, expected_trips = [], [], [], []
    trip_id, point_id, fuel_id = 1, 1, 1
    tank = {1: 0.0, 2: 0.0}  # km since last full tank, per car

    def drive(day, hh, mm, a, b, car, mine=True, not_my_car=False, purpose=None, note=None, traffic=1.0):
        nonlocal trip_id, point_id
        t0 = ms(day, hh, mm) + rng.randint(-600, 600) * 1000
        fixes, road_m, gps_m, t_end = sample(a, b, t0, traffic)
        top = max(f["speedMetersPerSecond"] for f in fixes)
        trips.append({
            "id": trip_id, "startTime": fixes[0]["time"], "endTime": t_end, "distanceMeters": round(road_m, 1),
            "topSpeedMetersPerSecond": round(top, 2), "isMine": 1 if mine else 0, "carId": car,
            "deletedAt": None, "isManual": 0, "fromPlace": None, "toPlace": None, "plannedRoute": None,
            "isRoundTrip": 0, "notMyCar": 1 if not_my_car else 0, "purpose": purpose, "purposeNote": note,
        })
        for f in fixes:
            points.append({"id": point_id, "tripId": trip_id, **f})
            point_id += 1
        expected_trips.append({"id": trip_id, "day": day.isoformat(), "car": car, "km": road_m / 1000,
                               "mine": mine and not not_my_car, "notMyCar": not_my_car, "business": purpose == "BUSINESS"})
        if not not_my_car:
            tank[car] += road_m / 1000
        trip_id += 1
        return t_end

    def fill(day, hh, car, full=True, litres=None):
        nonlocal fuel_id
        real = CARS[car - 1][2]
        used = tank[car] * real / 100 * rng.uniform(0.97, 1.03)
        l = round(litres if litres else max(used, 5.0), 2)
        name, lat, lon, _ = PLACES["station"]
        fuel.append({"id": fuel_id, "time": ms(day, hh, 30), "litres": l, "pricePerLitre": round(rng.uniform(1.52, 1.71), 3),
                     "isFullTank": 1 if full else 0, "stationName": name, "latitude": lat, "longitude": lon,
                     "tripId": None, "carId": car, "deletedAt": None})
        fuel_id += 1
        if full:
            tank[car] = 0.0

    clients = [("client_boisbriand", "Quote visit"), ("client_longueuil", "Site measurement"), ("client_terrebonne", "Delivery")]
    d = start
    while d <= end:
        wd = d.weekday()
        if wd < 5:
            car = 1
            drive(d, 7, 55, "home", "work", car, traffic=rng.uniform(1.2, 1.6))
            if wd in (1, 3):
                c, why = clients[(d.toordinal() // 7 + wd) % 3]
                drive(d, 11, 0, "work", c, car, purpose="BUSINESS", note=why, traffic=1.1)
                drive(d, 13, 30, c, "work", car, purpose="BUSINESS", note=f"Return from {why.lower()}", traffic=1.1)
            drive(d, 17, 25, "work", "home", car, traffic=rng.uniform(1.3, 1.8))
            if wd == 2:
                drive(d, 19, 0, "home", "gym", 2)
                drive(d, 20, 30, "gym", "home", 2)
        elif wd == 5:
            drive(d, 10, 15, "home", "mall", 2)
            drive(d, 12, 0, "mall", "home", 2, mine=(d.day % 3 != 0))  # someone else drives back sometimes
        else:
            if d.day % 2 == 0:
                drive(d, 14, 0, "home", "mall", 1, not_my_car=(d.day % 4 == 0))  # a friend's car now and then
        for car, _, _ in CARS:
            if tank[car] > (420 if car == 1 else 380):
                drive(d, 18, 40, "home", "station", car)
                fill(d, 18, car)
                drive(d, 18, 55, "station", "home", car)
        if wd == 4 and d.day % 2 == 1:
            fill(d, 12, 1, full=False, litres=20.0)
        d += timedelta(days=1)

    # One trip typed in by hand: the phone wasn't along.
    t0 = ms(end - timedelta(days=3), 15, 0)
    trips.append({"id": trip_id, "startTime": t0, "endTime": t0 + 35 * 60_000, "distanceMeters": 31_500.0,
                  "topSpeedMetersPerSecond": None, "isMine": 1, "carId": 1, "deletedAt": None, "isManual": 1,
                  "fromPlace": "Office (test)", "toPlace": "Client: Longueuil (test)", "plannedRoute": None,
                  "isRoundTrip": 0, "notMyCar": 0, "purpose": "BUSINESS", "purposeNote": "Manual trip: contract signing"})
    expected_trips.append({"id": trip_id, "day": (end - timedelta(days=3)).isoformat(), "car": 1, "km": 31.5,
                           "mine": True, "notMyCar": False, "business": True})

    first = ms(start, 9, 0)
    backup = {
        "format": "gps-tracker-backup", "version": 1, "createdAt": ms(end, 21, 0),
        "main": {"cars": [{"id": c, "name": n} for c, n, _ in CARS], "trips": trips, "route_points": points, "fuel_ups": fuel},
        "garage": {
            "car_specs": [
                {"carId": 1, "make": "BMW", "model": "428i", "year": 2016, "trim": "xDrive Gran Coupe", "horsepower": 241, "torqueNm": 350,
                 "engine": "2.0L turbo I4", "drivetrain": "AWD", "fuelTankLitres": 60.0, "odometerKm": 118_400.0, "odometerSetAt": first, "plate": None},
                {"carId": 2, "make": "Honda", "model": "Civic", "year": 2019, "trim": "EX", "horsepower": 158, "torqueNm": 187,
                 "engine": "2.0L I4", "drivetrain": "FWD", "fuelTankLitres": 47.0, "odometerKm": 64_200.0, "odometerSetAt": first, "plate": None}],
            "maintenance_items": [
                {"id": 1, "carId": 1, "name": "Oil change", "kind": "OIL", "intervalKm": 8000, "intervalMonths": 12, "lastDoneAt": ms(start - timedelta(days=150), 10, 0), "remindedAt": None},
                {"id": 2, "carId": 1, "name": "Seasonal tire swap", "kind": "TIRE_SWAP", "intervalKm": None, "intervalMonths": 6, "lastDoneAt": ms(start + timedelta(days=5), 10, 0), "remindedAt": None},
                {"id": 3, "carId": 2, "name": "Oil change", "kind": "OIL", "intervalKm": 8000, "intervalMonths": 12, "lastDoneAt": ms(start - timedelta(days=40), 10, 0), "remindedAt": None}],
            "maintenance_logs": [
                {"id": 1, "itemId": 2, "carId": 1, "name": "Seasonal tire swap", "time": ms(start + timedelta(days=5), 10, 0), "cost": 89.99, "odometerKm": 118_700.0, "note": "Winter tires on (test)"}],
            "places": [{"id": i + 1, "name": v[0], "latitude": v[1], "longitude": v[2], "kind": v[3]}
                       for i, (k, v) in enumerate(PLACES.items()) if k in ("home", "work", "client_boisbriand", "client_longueuil", "client_terrebonne")],
            "drive_insights": [],
        },
        "racing": {"race_runs": [], "tracks": [], "lap_sessions": [], "laps": []},
        "prefs": {},
    }
    with open(f"{out}/driven-test-data.json", "w") as f:
        json.dump(backup, f, separators=(",", ":"))

    # What the app should show.
    year = end.year
    mine_year = [t for t in expected_trips if t["mine"] and t["day"].startswith(str(year))]
    business = [t for t in mine_year if t["business"]]
    car_total = {c: sum(t["km"] for t in expected_trips if t["car"] == c and not t["notMyCar"] and t["day"].startswith(str(year))) for c, _, _ in CARS}
    biz_km = sum(t["km"] for t in business)
    week_start = end - timedelta(days=end.weekday())
    this_week = [t for t in expected_trips if t["mine"] and date.fromisoformat(t["day"]) >= week_start]
    expected = {
        "drives": len(trips), "routePoints": len(points), "fillUps": len(fuel), "cars": 2,
        "thisWeek": {"from": week_start.isoformat(), "drives": len(this_week), "km": round(sum(t["km"] for t in this_week), 1)},
        "logbook": {"year": year, "businessDrives": len(business), "businessKm": round(biz_km, 1),
                    "carTotalKm": {n: round(car_total[c], 1) for c, n, _ in CARS},
                    "valueAt2026Rates": round(min(biz_km, 5000) * 0.73 + max(biz_km - 5000, 0) * 0.67, 2)},
        "realLper100km": {n: lp for _, n, lp in CARS},
    }
    with open(f"{out}/expected.json", "w") as f:
        json.dump(expected, f, indent=2)
    print(json.dumps(expected, indent=2))


if __name__ == "__main__":
    main()
