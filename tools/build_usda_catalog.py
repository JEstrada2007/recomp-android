#!/usr/bin/env python3
"""Produce Recomp's compact, offline TSV from official FoodData Central CSV ZIPs."""
import argparse
import csv
import io
import math
import re
import zipfile
from collections import defaultdict
from pathlib import Path

# FDC nutrient IDs: energy (kcal), protein, carbohydrate by difference,
# total lipid, total dietary fiber. All values are per 100 g.
NUTRIENTS = {1008: "kcal", 1003: "protein", 1005: "carbs", 1004: "fat", 1079: "fiber"}
HEADER = ["fdc_id", "name", "aliases", "kcal", "protein", "carbs", "fat", "fiber"]
# Search aliases only; the original USDA name remains authoritative.
ALIASES = {
    "rice": "arroz", "egg": "huevo", "eggs": "huevos",
    "chicken": "pollo", "beef": "res carne", "pork": "cerdo",
    "plantain": "platano verde", "plantains": "platano verde",
    "banana": "banano guineo", "cheese": "queso", "milk": "leche",
    "beans": "frijol frejol", "lentils": "lentejas", "potato": "papa",
    "potatoes": "papas", "corn": "maiz choclo", "oats": "avena",
    "tuna": "atun", "bread": "pan", "apple": "manzana",
    "avocado": "aguacate", "onion": "cebolla", "tomato": "tomate",
    "carrot": "zanahoria", "yogurt": "yogur", "butter": "mantequilla",
    "oil": "aceite", "cooked": "cocido", "raw": "crudo", "boiled": "hervido",
    "fried": "frito", "roasted": "asado", "breast": "pechuga",
    "white": "blanco", "brown": "integral", "black": "negro",
    "cassava": "yuca", "sugar": "azucar", "salt": "sal", "water": "agua",
}

def clean(text):
    return " ".join(text.split())

def rows(archive, name):
    matches = [n for n in archive.namelist() if n.rsplit("/", 1)[-1] == name]
    if len(matches) != 1:
        raise ValueError(f"Expected exactly one {name}, got {len(matches)}")
    with archive.open(matches[0]) as raw:
        yield from csv.DictReader(io.TextIOWrapper(raw, encoding="utf-8-sig", newline=""))

def aliases(name):
    return " ".join(dict.fromkeys(ALIASES[w] for w in re.findall(r"[a-z]+", name.lower()) if w in ALIASES))

def number(raw):
    try:
        value = float(raw)
        return value if math.isfinite(value) and value >= 0 else None
    except (TypeError, ValueError):
        return None

def build(archives, output):
    foods = {}
    values = defaultdict(dict)
    for filename in archives:
        with zipfile.ZipFile(filename) as archive:
            local = {}
            for row in rows(archive, "food.csv"):
                fid = int(row["fdc_id"])
                name = clean(row["description"])
                if fid > 0 and name:
                    local[fid] = name
            for row in rows(archive, "food_nutrient.csv"):
                fid = int(row["fdc_id"])
                nid = int(row["nutrient_id"])
                if fid not in local or nid not in NUTRIENTS:
                    continue
                val = number(row["amount"])
                if val is not None:
                    key = NUTRIENTS[nid]
                    old = values[fid].get(key)
                    if old is not None and old != val:
                        raise ValueError(f"Conflicting nutrient: {fid}/{nid}")
                    values[fid][key] = val
            for fid, name in local.items():
                if fid in foods and foods[fid] != name:
                    raise ValueError(f"Conflicting food ID: {fid}")
                foods[fid] = name
    output = Path(output)
    output.parent.mkdir(parents=True, exist_ok=True)
    count = 0
    tmp = output.with_suffix(output.suffix + ".tmp")
    try:
        with tmp.open("w", encoding="utf-8", newline="\n") as out:
            out.write("\t".join(HEADER) + "\n")
            for fid, name in sorted(foods.items()):
                n = values[fid]
                if "kcal" not in n or "protein" not in n:
                    continue
                nums = [format(n[k], ".12g") if k in n else "" for k in HEADER[3:]]
                out.write("\t".join([str(fid), name, aliases(name), *nums]) + "\n")
                count += 1
        if not count:
            raise ValueError("No usable food records")
        tmp.replace(output)
    finally:
        tmp.unlink(missing_ok=True)
    return count

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archives", nargs="+", type=Path)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    print(f"Generated {build(args.archives, args.output)} foods: {args.output}")
