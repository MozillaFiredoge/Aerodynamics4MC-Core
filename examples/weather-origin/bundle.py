"""Build a standalone offline copy of this experiment, without a JS toolchain."""
from pathlib import Path

source = Path(__file__).resolve().parent
output = source.parents[1] / "build/weather-origin/Weather-Lab.html"
html = (source / "index.html").read_text(encoding="utf-8")
for script in ("slice.js", "experiment.js", "view.js"):
    tag = f'<script src="{script}"></script>'
    if html.count(tag) != 1:
        raise ValueError(f"Missing or duplicate script: {script}")
    code = (source / script).read_text(encoding="utf-8")
    html = html.replace(tag, f"<script>\n{code}\n</script>")
output.parent.mkdir(parents=True, exist_ok=True)
output.write_text(html, encoding="utf-8")
print(output)
