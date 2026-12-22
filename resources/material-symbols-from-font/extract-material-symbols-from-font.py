#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
extract-material-symbols-from-font.py
从本地 Material Symbols 可变字体提取 SVG。

轴组合：
  Weight  100 / 200 / 300 / 400 / 500 / 600 / 700
  Fill    0 / 1
  Grade   0
  opsz    24
  风格    Outlined / Rounded / Sharp

输出结构：
  outlined/default/   home.svg
  outlined/fill1/     home.svg
  outlined/wght100/   home.svg
  ...

FILL=1 时优先使用字体里的 name.fill 字形；没有该字形时，对原字形实例化 FILL=1。
字体文件与本脚本放在同一目录。
"""

from __future__ import annotations

import argparse
import re
import sys
import time
from concurrent.futures import ProcessPoolExecutor, as_completed
from pathlib import Path

from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

SCRIPT_DIR = Path(__file__).resolve().parent
FAMILIES = {
    "outlined": "MaterialSymbolsOutlined-VariableFont_FILL,GRAD,opsz,wght.ttf",
    "rounded": "MaterialSymbolsRounded-VariableFont_FILL,GRAD,opsz,wght.ttf",
    "sharp": "MaterialSymbolsSharp-VariableFont_FILL,GRAD,opsz,wght.ttf",
}
FAMILY_LABEL = {
    "outlined": "Outlined",
    "rounded": "Rounded",
    "sharp": "Sharp",
}
WEIGHTS = (100, 200, 300, 400, 500, 600, 700)
FILLS = (0, 1)
OPSZ = 24
GRAD = 0
NUMBER_RE = re.compile(r"[-+]?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?")


def style_token(wght: int, fill: int, grad: int = 0) -> str:
    """拼 style 目录名；全默认时是 default。拼接顺序是 wght -> grad -> fill。"""
    s = ("" if wght == 400 else f"wght{wght}") \
        + ("" if grad == 0 else f"grad{grad}") \
        + ("" if fill == 0 else "fill1")
    return s or "default"


def round_path_numbers(d: str, ndigits: int = 2) -> str:
    def repl(match: re.Match[str]) -> str:
        value = float(match.group(0))
        text = f"{value:.{ndigits}f}".rstrip("0").rstrip(".")
        return text if text not in ("", "-0") else "0"

    return NUMBER_RE.sub(repl, d)


def icon_names(font: TTFont) -> list[str]:
    names = []
    for name in font.getGlyphOrder():
        if name == ".notdef" or name.startswith(".") or name.endswith(".fill"):
            continue
        names.append(name)
    return names


def extract_path(glyphset, glyph_name: str) -> str:
    pen = SVGPathPen(glyphset)
    # 字体 Y 向上，官方 24px SVG 使用 viewBox="0 -960 960 960"
    tpen = TransformPen(pen, (1, 0, 0, -1, 0, 0))
    glyphset[glyph_name].draw(tpen)
    return round_path_numbers(pen.getCommands())


def svg_document(path_d: str) -> str:
    return (
        '<svg xmlns="http://www.w3.org/2000/svg" height="24" '
        f'viewBox="0 -960 960 960" width="24"><path d="{path_d}"/></svg>\n'
    )


def extract_family(
    family: str,
    font_path: str,
    out_dir: str,
    names_limit: int,
    skip_existing: bool,
) -> dict:
    font_file = Path(font_path)
    dest_root = Path(out_dir) / family
    probe = TTFont(font_file)
    names = icon_names(probe)
    glyph_set_names = set(probe.getGlyphOrder())
    probe.close()
    if names_limit:
        names = names[:names_limit]

    written = 0
    skipped = 0
    failed = 0
    started = time.time()

    for wght in WEIGHTS:
        for fill in FILLS:
            style = style_token(wght, fill, GRAD)
            style_dir = dest_root / style
            style_dir.mkdir(parents=True, exist_ok=True)
            font = TTFont(font_file)
            inst = instantiateVariableFont(
                font,
                {"FILL": float(fill), "GRAD": float(GRAD), "opsz": float(OPSZ), "wght": float(wght)},
                inplace=True,
                overlap=True,
            )
            glyphset = inst.getGlyphSet()
            for name in names:
                dest = style_dir / f"{name}.svg"
                if skip_existing and dest.is_file() and dest.stat().st_size > 0:
                    skipped += 1
                    continue
                glyph_name = name
                if fill == 1 and f"{name}.fill" in glyph_set_names:
                    glyph_name = f"{name}.fill"
                try:
                    path_d = extract_path(glyphset, glyph_name)
                    dest.write_text(svg_document(path_d), encoding="utf-8", newline="\n")
                    written += 1
                except Exception as exc:
                    failed += 1
                    print(f"  !! {family}/{style}/{name}: {exc}", flush=True)
            inst.close()

    return {
        "family": family,
        "icons": len(names),
        "written": written,
        "skipped": skipped,
        "failed": failed,
        "seconds": round(time.time() - started, 1),
    }


def parse_families(text: str) -> list[str]:
    if text == "all":
        return list(FAMILIES)
    families = []
    for item in text.split(","):
        key = item.strip().lower()
        if not key:
            continue
        if key in FAMILIES:
            families.append(key)
        else:
            raise SystemExit(f"未知风格: {item}")
    return families


def main() -> int:
    parser = argparse.ArgumentParser(description="从 Material Symbols 可变字体提取 SVG")
    parser.add_argument(
        "-i",
        "--font-root",
        default=str(SCRIPT_DIR),
        help="字体目录，默认与本脚本相同",
    )
    parser.add_argument(
        "-o",
        "--out",
        default=str(SCRIPT_DIR),
        help="输出目录，默认与本脚本相同",
    )
    parser.add_argument("--families", default="all", help="outlined,rounded,sharp 或 all")
    parser.add_argument("--limit", type=int, default=0, help="每种风格只处理前 N 个图标")
    parser.add_argument("--workers", type=int, default=3, help="按风格并行的进程数")
    parser.add_argument("--no-skip-existing", action="store_true", help="已有文件也重新提取")
    parser.add_argument("--dry-run", action="store_true", help="只统计数量，不写文件")
    args = parser.parse_args()

    font_root = Path(args.font_root)
    out_dir = Path(args.out)
    families = parse_families(args.families)
    skip_existing = not args.no_skip_existing

    print("字体目录:", font_root)
    jobs = []
    for family in families:
        font_path = font_root / FAMILIES[family]
        if not font_path.is_file():
            raise SystemExit(f"找不到字体: {font_path}")
        font = TTFont(font_path)
        names = icon_names(font)
        font.close()
        if args.limit:
            names = names[: args.limit]
        per_icon = len(WEIGHTS) * len(FILLS)
        print(
            f"  {FAMILY_LABEL[family]:<8} {len(names):>5} 个图标 × {per_icon} 变体"
            f" = {len(names) * per_icon:>6} 个 SVG"
        )
        jobs.append((family, str(font_path), str(out_dir), args.limit, skip_existing))

    total = 0
    for family in families:
        font = TTFont(font_root / FAMILIES[family])
        count = len(icon_names(font)[: args.limit] if args.limit else icon_names(font))
        font.close()
        total += count * len(WEIGHTS) * len(FILLS)
    print(f"  {'合计':<8} 预计 {total} 个 SVG")
    print("输出目录:", out_dir)
    if args.dry_run:
        return 0

    out_dir.mkdir(parents=True, exist_ok=True)
    started = time.time()
    results = []
    workers = max(1, min(args.workers, len(jobs)))
    if workers == 1:
        for job in jobs:
            result = extract_family(*job)
            results.append(result)
            print(
                f"完成 {FAMILY_LABEL[result['family']]}: 写入 {result['written']}，"
                f"跳过 {result['skipped']}，失败 {result['failed']}，用时 {result['seconds']} 秒",
                flush=True,
            )
    else:
        with ProcessPoolExecutor(max_workers=workers) as pool:
            futures = {pool.submit(extract_family, *job): job[0] for job in jobs}
            for future in as_completed(futures):
                result = future.result()
                results.append(result)
                print(
                    f"完成 {FAMILY_LABEL[result['family']]}: 写入 {result['written']}，"
                    f"跳过 {result['skipped']}，失败 {result['failed']}，用时 {result['seconds']} 秒",
                    flush=True,
                )

    written = sum(item["written"] for item in results)
    skipped = sum(item["skipped"] for item in results)
    failed = sum(item["failed"] for item in results)
    print(
        f"\n全部完成：写入 {written}，跳过 {skipped}，失败 {failed}，"
        f"用时 {(time.time() - started) / 60:.1f} 分钟"
    )
    print("输出到", out_dir.resolve())
    return 0 if failed == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
