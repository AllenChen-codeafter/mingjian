#!/usr/bin/env python3
"""Generate Android VectorDrawables from the supplied 鸣涧潮生 SVG artwork."""
from pathlib import Path
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "docs/branding/chaosheng-logo"
OUT = ROOT / "android/app/src/main/res/drawable"
SVG = "{http://www.w3.org/2000/svg}"


def gradient(path: ET.Element, root: ET.Element) -> str:
    reference = path.attrib.get("fill", "")
    if not reference.startswith("url(#"):
        return f'        android:fillColor="{path.attrib.get("fill", "#FFFFFF")}"\n'
    gradient_id = reference.removeprefix("url(#").removesuffix(")")
    definition = root.find(f".//{SVG}linearGradient[@id='{gradient_id}']")
    if definition is None:
        raise ValueError(f"Missing gradient {gradient_id}")
    attrs = definition.attrib
    lines = [
        '        <aapt:attr name="android:fillColor">',
        "            <gradient",
        f'                android:startX="{attrs["x1"]}"',
        f'                android:startY="{attrs["y1"]}"',
        f'                android:endX="{attrs["x2"]}"',
        f'                android:endY="{attrs["y2"]}"',
        '                android:type="linear">',
    ]
    for stop in definition.findall(f"{SVG}stop"):
        offset = stop.attrib["offset"].removesuffix("%")
        if offset != stop.attrib["offset"]:
            offset = str(float(offset) / 100)
        lines.append(
            f'                <item android:offset="{offset}" '
            f'android:color="{stop.attrib["stop-color"]}" />'
        )
    lines.extend(["            </gradient>", "        </aapt:attr>"])
    return "\n".join(lines) + "\n"


def generate(source_name: str, output_name: str, width: int, height: int) -> None:
    root = ET.parse(SOURCE / source_name).getroot()
    view_box = root.attrib["viewBox"].split()
    paths = root.findall(f"{SVG}path")
    if len(paths) != 1:
        raise ValueError(f"Expected one outlined path in {source_name}")
    path = paths[0]
    content = (
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    xmlns:aapt="http://schemas.android.com/aapt"\n'
        f'    android:width="{width}dp"\n'
        f'    android:height="{height}dp"\n'
        f'    android:viewportWidth="{view_box[2]}"\n'
        f'    android:viewportHeight="{view_box[3]}">\n'
    )
    if path.attrib.get("fill", "").startswith("url(#"):
        content += (
            f'    <path\n        android:pathData="{path.attrib["d"]}">\n'
            f'{gradient(path, root)}'
            "    </path>\n"
        )
    else:
        content += (
            f'    <path\n        android:fillColor="{path.attrib.get("fill", "#FFFFFF")}"\n'
            f'        android:pathData="{path.attrib["d"]}" />\n'
        )
    content += "</vector>\n"
    (OUT / output_name).write_text(content, encoding="utf-8")


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    generate("M图标.svg", "ic_brand_logo.xml", 30, 18)
    generate("鸣涧潮生中文字标.svg", "ic_brand_wordmark.xml", 82, 20)
    print("Generated application brand VectorDrawables")


if __name__ == "__main__":
    main()
