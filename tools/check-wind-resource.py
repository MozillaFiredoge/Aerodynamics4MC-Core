#!/usr/bin/env python3
"""Analyse completed check-coarse-grid-runtime.py --wind-seed reports and replay their water routes."""
import argparse
import csv
import json
import math
import os
import struct
import subprocess
from base64 import b64encode
from collections import defaultdict
from itertools import groupby
from pathlib import Path
from statistics import fmean

ROOT = Path(__file__).resolve().parents[1]
STEP = 64
DAY = 24000 // STEP
MIN_SPEED = .50


def read_stations(server):
    with (server / "sites.csv").open() as data:
        sites = {(r["case"], r["site"]): r for r in csv.DictReader(data)}
    seeds = {int(r["seed"]) for r in sites.values()}
    if len(seeds) != 1 or any(int(r["observed"]) != 256 for r in sites.values()):
        raise ValueError(f"Incomplete site survey in {server}")
    seed, = seeds
    stations = defaultdict(list)
    with (server / "wind.csv").open() as data:
        rows = csv.reader(data)
        next(rows)
        for case, tick, site, u, v, _, _, signal in rows:
            if site.startswith("r"):
                continue
            series = stations[case, site]
            if int(tick) != STEP * len(series):
                raise ValueError(f"Out of order {case} {site} at {tick}")
            series.append((complex(float(u), float(v)), int(signal)))
    for case, length in [("base", DAY * 3), ("lake", DAY * 2)]:
        ids = {site for label, site in stations if case == label}
        if case == "lake" and not ids and "RESOURCE base only" in (server.parent / "console.log").read_text():
            continue
        if len(ids) != 26 or any(len(stations[case, s]) != length for s in ids):
            raise ValueError(f"Incomplete {case} time series in {server}")
    return seed, sites, stations


def matches(first, other):
    return abs(other) >= MIN_SPEED and (first.conjugate() * other).real >= abs(first * other) * math.sqrt(.5)


def predict(wind):
    # Every forecast starts in the evaluation period with sufficient horizontal wind.
    result = {"observations": len(wind), "windy": sum(abs(w) >= MIN_SPEED for w in wind)}
    for lag in (10, 20):
        valid = [i for i in range(len(wind) - lag) if abs(wind[i]) >= MIN_SPEED]
        hits = sum(all(matches(wind[i], w) for w in wind[i+1:i+lag+1]) for i in valid)
        result[f"starts_{lag}"] = len(valid)
        result[f"held_{lag}"] = hits
    yesterday, today = wind[:DAY], wind[DAY:]
    valid = [i for i, w in enumerate(yesterday) if abs(w) >= MIN_SPEED]
    result["starts_day"] = len(valid)
    result["same_time"] = sum(matches(yesterday[i], today[i]) for i in valid)
    # Average number of hits if the day-3 time were drawn uniformly for each forecast.
    result["random_time_expected"] = sum(matches(yesterday[i], w) for i in valid for w in today) / DAY
    return result


def probe(series):
    return sum(signal > 0 for _, signal in series)


def measure(seed, sites, records):
    natural = {s: samples for (case, s), samples in records.items() if case == "base"}
    result = {"seed": seed, **predict([w for w, _ in natural["spawn"][DAY:]])}
    # Rank the 25 stations by day 1 alone, break ties by site name. Never reselect during evaluation.
    cells = sorted(s for s in natural if s.startswith("g"))
    pick = max(cells, key=lambda s: probe(natural[s][:DAY]))

    def windy(samples):
        return sum(abs(w) >= MIN_SPEED for w, _ in samples)

    windy_pick = max(cells, key=lambda s: windy(natural[s][:DAY]))
    # One reading per site, 32 seconds apart, starting 150.4 seconds after sunrise.
    walk = ["g0_0", "g1_0", "g0_1", "g-1_0", "g0_-1"]
    quick = max(enumerate(walk), key=lambda item: round(abs(natural[item[1]][47 + 10 * item[0]][0]), 2))[1]
    result.update(
        quick_station=quick,
        wind_quick=windy(natural[quick][DAY:]),
        wind_mean=fmean(windy(natural[s][DAY:]) for s in cells),
        wind_station=windy_pick,
        wind_choice=windy(natural[windy_pick][DAY:]),
        wind_day2=windy(natural[windy_pick][DAY:2*DAY]),
        wind_day3=windy(natural[windy_pick][2*DAY:]),
        inactive_cells=sum(all(w == 0 for w, _ in natural[s]) for s in cells),
        signal_spawn=probe(natural["spawn"][DAY:]),
        signal_mean=fmean(probe(natural[s][DAY:]) for s in cells),
        choice=pick,
        signal_choice=probe(natural[pick][DAY:]),
        signal_day2=probe(natural[pick][DAY:2*DAY]),
        signal_day3=probe(natural[pick][2*DAY:]),
    )
    if ("lake", "g0_0") not in records:
        return result, None
    water = float(sites["base", "g0_-1"]["water"])
    if float(sites["lake", "g0_-1"]["water"]) != 1:
        raise ValueError("Water treatment not applied")
    lake = {"seed": seed, "original_water": water}
    for label, start in (("day", 4000), ("night", 16000)):
        for case in ("base", "lake"):
            south = [w.imag for i, (w, _) in enumerate(records[case, "g0_0"][DAY:2*DAY])
                     if start <= i * STEP < start + 6000]
            lake[f"{label}_{case}"] = fmean(south)
        lake[f"{label}_delta"] = lake[f"{label}_lake"] - lake[f"{label}_base"]
    return result, lake


def replay(servers, output):
    dev = ROOT / "versions/1.21.1-neoforge/build/moddev"
    content, = (servers[0] / "mods").glob("aerodynamics4mc-content-*.jar")
    merged, = (dev / "artifacts").glob("neoforge-*-merged.jar")
    cp = os.pathsep.join((str(content), str(merged), (dev / "serverRunClasspath.txt").read_text().splitlines()[1]))
    if any((s / "mods" / content.name).read_bytes() != content.read_bytes() for s in servers[1:]):
        raise ValueError("Different content jars across trials")
    classes = output / "classes"
    classes.mkdir(exist_ok=True)
    subprocess.run(["javac", "-proc:none", "--release", "21", "-cp", cp, "-d", classes,
                    ROOT / "src/client/java/com/aerodynamics4mc/client/CourseWind.java",
                    ROOT / "tools/tests/SailingWindReplay.java"], check=True, cwd=output)
    subprocess.run(["java", "-Xmx192m", "-cp", str(classes) + os.pathsep + cp,
                    "com.aerodynamics4mc.client.SailingWindReplay",
                    "trips.csv", *servers], check=True, cwd=output)
    routes = defaultdict(list)
    with (output / "trips.csv").open() as data:
        for row in csv.DictReader(data):
            routes[int(row["seed"]), row["direction"]].append((bool(int(row["depart"])), int(row["crossing_ticks"])))
    return routes


def repeat(trips):
    # If this direction beat rowing yesterday, would it do so at the same hour today?
    pairs = [(a > 0, b > 0) for (_, a), (_, b) in zip(trips, trips[DAY:])]
    prior = sum(won for won, _ in pairs)
    # +/- nine samples = 28.8 seconds. Use only departures with a fully observed window.
    windows = [pairs[i-9:i+10] for i in range(9, len(pairs) - 9) if pairs[i][0]]
    return dict(won_day2=prior, won_again=sum(a and b for a, b in pairs),
                random_time_expected=prior * fmean(b for _, b in pairs),
                windows=len(windows), robust=sum(all(b for _, b in w) for w in windows),
                jitter_expected=sum(fmean(b for _, b in w) for w in windows),
                baseline_expected=len(windows) * fmean(b for _, b in pairs))


def sail(rows):
    return dict(trials=len(rows), wins=sum(t > 0 for _, t in rows), departures=sum(go for go, _ in rows),
                hits=sum(go and t > 0 for go, t in rows), off_course=sum(t < 0 for _, t in rows))


def round_trips(seed, routes):
    """An independent return from rest, after unloading for ten seconds at 20 TPS."""
    departures = fast = cutoff = home = 0
    for direction, reverse in zip("NESW", "SWNE"):
        outward = routes.get((seed, direction), ())
        if not outward:
            continue
        inward = routes[seed, reverse]
        if len(outward) != len(inward):
            raise ValueError(f"Unpaired crossings for seed {seed}")
        departures += len(outward)
        for i, (_, ticks) in enumerate(outward):
            if ticks <= 0:
                continue
            fast += 1
            start = i + (ticks + 200 + STEP - 1) // STEP
            if start >= len(inward):
                cutoff += 1
            elif inward[start][1] > 0:
                home += 1
    return dict(seed=seed, departures=departures, fast_out=fast, end_of_log=cutoff,
                paired=fast - cutoff, fast_back=home, miss_back=fast - cutoff - home)


def course_checks(output):
    """Count each departure field once for the spatial comparison. Time changes are per boat."""
    totals = {}
    with (output / "course.csv").open() as data:
        for sample in csv.DictReader(data):
            row = totals.setdefault(sample["seed"], dict(seed=sample["seed"], fields=0, water_lull=0,
                                    chart_lull=0, false_alarm=0, missed=0, boats=0, became_weak=0, recovered=0))
            if sample["direction"] in ("E", "S"):
                water = sample["water_lull"] == "true"
                chart = sample["lull"] != "none"
                row["fields"] += 1
                row["water_lull"] += water
                row["chart_lull"] += chart
                row["false_alarm"] += chart and not water
                row["missed"] += water and not chart
            row["boats"] += 1
            row["became_weak"] += sample["became_weak"] == "true"
            row["recovered"] += sample["recovered"] == "true"
    return list(totals.values())


def save(output, name, rows):
    with (output / name).open("w", newline="") as file:
        writer = csv.DictWriter(file, fieldnames=rows[0].keys())
        writer.writeheader()
        writer.writerows(rows)


def percent(n, d):
    return f"{n / d:5.1%}" if d else "    —"


def timetable(output, stations, routes):
    """Two rows per heading. Preserve the unsampled tail of day 3 as an empty interval."""
    colors = ["#dde3e7", "#7dadce", "#c16522", "#007560"]
    labels = ["没达标", "错过的好风", "看风出发，没达标", "看风出发，达标"]
    names = dict(E="东", W="西", N="北", S="南")
    y = 124
    shapes = []

    def label(x, y, text, size=14):
        shapes.append(f'<text x="{x}" y="{y}" fill="#183144" font-size="{size}">{text}</text>')

    def bar(x, y, width, height, color):
        shapes.append(f'<rect x="{x}" y="{y}" width="{width}" height="{height}" fill="{color}"/>')

    label(24, 32, "64 格水道 · 什么时候扬帆能跑赢划桨基准", 21)
    label(24, 56, "每个方向上行为第 2 天，下行为第 3 天。每 3.2 秒试一次，末尾留白处缺少完整航程。")
    for x, color, name in zip([24, 166, 400, 580], colors, labels):
        bar(x, 72, 18, 13, color)
        label(x + 26, 84, name)
    for i in range(5):
        label(138 + 187.5 * i, 111, ["日出", "正午", "日落", "午夜", "日出"][i])
    for row in stations:
        seed = row["seed"]
        label(24, y + 20, f"种子 {seed}", 15)
        if not row["trials"]:
            label(171, y + 20, "调查范围内未找到合格水道")
            y += 35
        for (key, direction), trips in routes.items():
            if key != seed:
                continue
            label(102, y + 20, "向" + names[direction])
            for samples in (trips[:DAY], trips[DAY:]):
                x = 152
                for flag, run in groupby(2 * go + (t > 0) for go, t in samples):
                    width = 2 * len(list(run))
                    bar(x, y, width, 12, colors[flag])
                    x += width
                y += 14
            y += 5
        y += 9
        if row["trials"]:
            for i in range(5):
                bar(152 + 187.5 * i, y - 75, 1, 61, "#93a6b1")
    label(24, y + 18, "试验规则为起点风速至少 0.70 m/s，吹向前方或正侧方。达标要求自动调帆、全程不划桨，在 556 刻内到达。")
    svg = (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 944 {y+38}" font-family="Noto Sans CJK SC,Microsoft YaHei,sans-serif">'
           '<rect width="100%" height="100%" fill="#fff"/>' + "\n".join(shapes) + "</svg>\n")
    (output / "windows.svg").write_text(svg, encoding="utf-8")


def station_map(sites, records):
    # Encode speed (mm/s), compass and redstone for the two evaluation days.
    # Keep the threshold decision separate so rounding cannot flip a reading.
    result = {}
    for (case, name), samples in records.items():
        if case != "base":
            continue
        site = sites[case, name]
        data = bytearray()
        for wind, signal in samples[DAY:]:
            compass = math.floor(math.atan2(wind.real, -wind.imag) * 4 / math.pi + .5) % 8
            flags = (abs(wind) >= MIN_SPEED) << 7 | compass << 4 | signal
            data += struct.pack("<HB", round(abs(wind) * 1000), flags)
        result[name] = dict(x=int(site["x"]), y=int(site["y"]), z=int(site["z"]), water=float(site["water"]),
                            series=b64encode(data).decode("ascii"))
    return result


def write_atlas(output, stations, fields, routes):
    data = []
    for row, field in zip(stations, fields):
        # Seeds are signed 64-bit identifiers and can exceed JavaScript integer precision.
        seed = row["seed"]
        trips = {direction: "".join(str(2 * go + (ticks > 0)) for go, ticks in samples)
                 for (key, direction), samples in routes.items() if key == seed}
        data.append(dict(seed=str(seed), wind=row["wind_station"], signal=row["choice"], field=field, trips=trips))
    template = Path(__file__).with_name("wind-atlas.html").read_text(encoding="utf-8")
    report = template.replace("__STUDY__", json.dumps(data, separators=(",", ":")))
    (output / "Wind-Atlas.html").write_text(report, encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("reports", type=Path, nargs="+", help="Report directories printed by the isolated server")
    parser.add_argument("--output", type=Path, default=ROOT / "build/wind-study/results")
    args = parser.parse_args()
    output = args.output.resolve()
    output.mkdir(exist_ok=True, parents=True)
    servers = [p.resolve() / "server" for p in args.reports]
    stations, lakes, directions, fields = [], [], [], []
    for s in servers:
        if (s / "result.txt").read_text().strip() != "PASS":
            raise ValueError(f"Server checks failed in {s}")
        seed, sites, records = read_stations(s)
        row, lake = measure(seed, sites, records)
        fields.append(station_map(sites, records))
        if any(r["seed"] == row["seed"] for r in stations):
            raise ValueError(f"Duplicate seed {row['seed']}")
        stations.append(row)
        if lake is not None:
            lakes.append(lake)
    routes = replay(servers, output)
    for row in stations:
        by_seed = []
        for (seed, direction), trips in routes.items():
            if seed == row["seed"]:
                by_seed.extend(trips)
                directions.append({"seed": seed, "direction": direction, **sail(trips), **repeat(trips)})
        row.update(sail(by_seed))
    timetable(output, stations, routes)
    write_atlas(output, stations, fields, routes)
    save(output, "stations.csv", stations)
    save(output, "round-trips.csv", [round_trips(row["seed"], routes) for row in stations])
    checks = course_checks(output)
    if checks:
        save(output, "course-checks.csv", checks)
    if lakes:
        save(output, "lakes.csv", lakes)
    if directions:
        save(output, "directions.csv", directions)
    totals = {key: sum(s[key] for s in stations) for key in stations[0] if key not in ("seed", "choice", "wind_station", "quick_station")}
    print("seed    wind   hold32 hold64  day+1  random  probe  picked blind   go   hit")
    for row in stations + [{"seed": "all", **totals}]:
        print(f"{row['seed']:>4}", *[percent(row[x], row[y]) for x, y in [
            ("windy", "observations"), ("held_10", "starts_10"), ("held_20", "starts_20"),
            ("same_time", "starts_day"), ("random_time_expected", "starts_day"),
            ("signal_mean", "observations"), ("signal_choice", "observations"),
            ("wins", "trials"), ("departures", "trials"), ("hits", "departures")]])
    print(totals)
    if directions:
        print("Repeat crossings, same direction",
              {k: sum(d[k] for d in directions) for k in ("won_day2", "won_again", "random_time_expected",
                                              "windows", "robust", "jitter_expected", "baseline_expected")})


if __name__ == "__main__":
    main()
