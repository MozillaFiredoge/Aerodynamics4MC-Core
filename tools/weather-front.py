#!/usr/bin/env python3
"""Turn one or more WeatherFrontTrial server directories into a portable, offline replay."""
import argparse
import base64
import csv
import json
import math
import mmap
import struct
from pathlib import Path

# Big-endian float columns in the same X-major order as ThermalDomain.Frame.
CELL = struct.Struct(">8f")
SAMPLE = struct.Struct("<hhHHH")
WINDOW = 96


def extract(folder):
    lines = (folder / "front.txt").read_text().splitlines()
    key, *dims = lines[0].split()
    cx, cz, width, spacing, step = map(int, dims)
    terrain = [tuple(map(float, row.split())) for row in lines[1:]]
    if width < 3 or len(terrain) != width ** 2 or min(step, spacing) <= 0:
        raise ValueError(f"Invalid weather metadata at {folder}")
    border = max(1, width // 6)
    size = width - 2 * border
    cells = [x * width + z for x in range(border, width - border)
             for z in range(border, width - border)]
    frame_bytes = width ** 2 * CELL.size
    with (folder / "front.bin").open("rb") as stream, mmap.mmap(stream.fileno(), 0, access=mmap.ACCESS_READ) as data:
        frames, remainder = divmod(len(data), frame_bytes)
        if remainder or frames < 2:
            raise ValueError(f"Incomplete weather recording at {folder}")

        def sample(t, index):
            return CELL.unpack_from(data, frame_bytes * t + CELL.size * cells[index])

        # Follow the first arrival at the pier. In generated worlds, select
        # the strongest outflow outside the nesting skirt. Keep dry runs too.
        center = len(cells) // 2
        peak = (-1, 0, center)
        rain_peak = (-1, 0, center)
        wet = 0
        # Count distinct cells. Require six dry samples including the
        # crossing, then the local rain stage 2 to 10 samples later.
        last_wet = [-1] * len(cells)
        previous = [0.0] * len(cells)
        crossings = [[] for _ in cells]
        lead = set()
        arrival = None
        center_rain = center_speed = 0
        for t in range(frames):
            for i in range(len(cells)):
                _, _, r, _, s, *_ = sample(t, i)
                if r >= .01:
                    wet += 1
                    last_wet[i] = t
                if previous[i] < .5 <= s and t - last_wet[i] >= 6:
                    crossings[i].append(t)
                if r >= .085 and crossings[i]:
                    if any(2 <= t - onset <= 10 for onset in crossings[i]):
                        lead.add(i)
                    crossings[i].clear()
                previous[i] = s
                if s > peak[0]:
                    peak = s, t, i
                if r > rain_peak[0]:
                    rain_peak = r, t, i
                if i == center:
                    if arrival is None and s >= .5:
                        arrival = t
                    center_rain = max(r, center_rain)
                    center_speed = max(s, center_speed)
        if key == "bay" and arrival is not None:
            event, station, reason = arrival, center, "定位到栈桥外流首次超过 0.5 m/s 的时刻"
        elif peak[0] >= .005:
            _, event, station = peak
            reason = "定位到本次试验外流最强处"
        elif rain_peak[0] >= .001:
            _, event, station = rain_peak
            reason = "定位到本次试验降雨最强处"
        else:
            event, station, reason = frames // 2, center, "中心观测点 · 未测到明显外流"

        count = min(frames, WINDOW)
        start = min(max(0, event - 26), frames - count)
        buffer = bytearray()
        for t in range(start, start + count):
            for i in range(len(cells)):
                u, v, rain, head, speed, _, kelvin, _ = sample(t, i)
                # Inverse of the surface temperature estimate in ColdPool.
                cooling = kelvin * (1 - 40 / 520) * head / (9.81 * 40)
                values = (u, v, rain, cooling, speed)
                if not all(map(math.isfinite, values)):
                    raise ValueError("Non-finite observation")
                buffer += SAMPLE.pack(round(u * 100), round(v * 100), round(rain * 1000),
                                      round(cooling * 100), round(speed * 100))
    print(f"{key}  event={event * step}  station={station}  frames={start}..{start + count - 1}")
    summary = dict(site=key, days=frames * step / 24000, cells=len(cells), frames=frames,
                   wet_samples=wet, cells_with_lead=len(lead),
                   peak_mm_h=round(rain_peak[0], 5), peak_outflow_m_s=round(peak[0], 5),
                   center_mm_h=round(center_rain, 5), center_outflow_m_s=round(center_speed, 5))
    return summary, dict(name="迎风湾 · 栈桥" if key == "bay" else f"生存种子 {int(key)}",
                x=cx, z=cz, n=size, spacing=spacing, step=step, days=frames * step / 24000,
                start=start, count=count, index=event - start, station=station, reason=reason,
                ground=[[round(terrain[i][0]), round(terrain[i][1] * 100)] for i in cells],
                data=base64.b64encode(buffer).decode("ascii"))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("recordings", nargs="+", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    if args.output.suffix.lower() != ".html":
        parser.error("Choose an .html file for --output")
    template = Path(__file__).with_suffix(".html").read_text(encoding="utf-8")
    rows, clips = zip(*(extract(path) for path in args.recordings))
    records = json.dumps(clips, separators=(",", ":"), allow_nan=False)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(template.replace("__RECORDINGS__", records), encoding="utf-8")
    table = args.output.with_suffix(".csv")
    with table.open("w", newline="", encoding="utf-8") as stream:
        writer = csv.DictWriter(stream, fieldnames=list(rows[0]), lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)
    print(f"Replay saved to {args.output}, full-run measurements to {table}")
