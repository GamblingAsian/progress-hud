#!/usr/bin/env python3
"""Reads which blocks each MineBounds mine has from the official wiki into the file that the block finder uses.

    python3 scripts/mines.py

Needs Python 3.10 or newer and nothing else, and takes about two minutes, because it waits between pages. It writes
nothing if a page can't be read.

The wiki gives a rarity for each block, but no percentages. It also gives the average price of a block for most mines.
With SHARES for the four rarities, split evenly between the blocks of one rarity, those averages come out right in all
mines but a few early ones. A mine whose average doesn't come out, or that has none, gets "sure": false.
"""
import datetime
import json
import pathlib
import re
import time
import urllib.request

WIKI = "https://minebounds.com/wiki/"
OUTPUT = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/progresshud/mines.json"
# Common, Uncommon, Rare, Ultra Rare. Also in BlockFinder.java.
SHARES = (70, 25, 4.5, 0.5)
# The Echo Mine has one kind of block, and the Enigma Mine only rock that turns into other blocks.
SKIP = {"echo_mine", "enigma_mine"}
# Blocks that Minecraft doesn't have, so there is no icon for them.
SERVER_ONLY = {"cobalt", "mutated_remnants"}


def read(path):
    time.sleep(1.5)
    request = urllib.request.Request(WIKI + path, headers={"User-Agent": "progress-hud-mines/1.0"})
    with urllib.request.urlopen(request, timeout=30) as response:
        return response.read().decode("utf-8")


def entry(html):
    """What the page's own data says about its mine. In it, numbers inside lists and objects point to other entries."""
    data = json.loads(re.search(r'<script[^>]*id="__NUXT_DATA__"[^>]*>(.*?)</script>', html, re.S)[1])

    def unpack(index):
        value = data[index]
        if isinstance(value, dict):
            return {key: unpack(i) for key, i in value.items()}
        return [unpack(i) for i in value] if isinstance(value, list) else value

    return unpack(next(i for i, x in enumerate(data) if isinstance(x, dict) and {"name", "type", "blocks"} <= x.keys()))


def rows(html):
    """The cells of the page's first table, which is the one with the blocks."""
    table = re.search(r"<table.*?</table>", html, re.S)[0]
    for row in re.findall(r"<tr.*?</tr>", table, re.S)[1:]:
        yield [re.sub("<[^>]+>", "", cell).strip() for cell in re.findall(r"<td.*?</td>", row, re.S)]


def access(mine):
    text, parts = mine["text"], []
    if letter := re.fullmatch(r"Mine ([A-Z])", mine["type"]):
        parts.append("Rank " + letter[1])
    if prestige := re.search(r"Prestige (\d+)", text):
        parts.append(f"Prestige {prestige[1]}+")
    if hours := re.search(r"open for 30 minutes every (\d+) hours", text):
        parts.append(f"open every {hours[1]}h")
    if "only once a week" in text:
        parts.append("weekends")
    return " · ".join(parts)


def average(slug, mine, deadlands):
    """The stated average price of a block and how far it can be off by rounding, or None."""
    if mine["type"] == "PvP Mine":
        stated = re.search(re.escape(mine["name"]) + r" \d ([\d.]+) gems on average", deadlands)
    else:
        stated = re.search(r"block is worth ([\d.]+) gems", mine["text"])
    # The Elder Mines' averages are whole gems.
    return (float(stated[1]), 0.5 if mine["type"] == "Elder Mine" else 0.05) if stated else None


def main():
    index = read("mines") + read("elder-mines") + read("delve") + read("mining")
    slugs = sorted(set(re.findall(r"/wiki/mines/([a-z0-9_]+)", index)) - SKIP)
    # The PvP mines' averages are only in a table there: name, pits, average.
    deadlands = " ".join(re.sub("<[^>]+>", " ", read("deadlands")).split())
    blocks, mines = {}, []
    for slug in slugs:
        html = read("mines/" + slug)
        mine, table = entry(html), list(rows(html))
        if len(table) != len(mine["blocks"]):
            raise SystemExit(f"{slug}: the table and the page's data differ. Nothing was written.")
        prices = [[] for _ in SHARES]
        for (block, rarity), cells in zip(mine["blocks"], table):
            price = re.fullmatch(r"(\d+) to (\d+)", cells[2])
            blocks[block] = {"id": block, "name": cells[0], "price": cells[2] if price else "",
                             "item": "" if block in SERVER_ONLY else "minecraft:" + block}
            prices[rarity].append((int(price[1]) + int(price[2])) / 2 if price else None)
        stated, sure = average(slug, mine, deadlands), False
        if stated and all(p and None not in p for p in prices):
            worked_out = sum(share / 100 * sum(p) / len(p) for share, p in zip(SHARES, prices))
            sure = abs(worked_out - stated[0]) <= stated[1] + 1e-6
        letter = mine["type"].removeprefix("Mine ") if len(slug) == 1 else ""
        mines.append({"name": mine["name"], "letter": letter, "access": access(mine), "sure": sure, "blocks": mine["blocks"]})
        print(f"{mine['name']}: {access(mine)}, average {stated and stated[0]}{'' if sure else ', shares not sure'}")

    if len([m for m in mines if m["letter"]]) != 26:
        raise SystemExit("Didn't find 26 mines from A to Z. Nothing was written.")
    # A to Z first, then the others by name.
    mines.sort(key=lambda m: (not m["letter"], m["letter"], m["name"]))
    result = {"source": WIKI + "mines", "read": datetime.date.today().isoformat(),
              "blocks": sorted(blocks.values(), key=lambda b: b["name"]), "mines": mines}
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    lines = [f'  "{key}": ' + (json.dumps(value) if isinstance(value, str) else
             "[\n    " + ",\n    ".join(json.dumps(x, ensure_ascii=False) for x in value) + "\n  ]") for key, value in result.items()]
    OUTPUT.write_text("{\n" + ",\n".join(lines) + "\n}\n", encoding="utf-8")
    print(f"{len(blocks)} blocks in {len(mines)} mines")


main()
