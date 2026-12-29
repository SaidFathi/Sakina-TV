"""Regenerate the local index from the Raed Addala November 2026 movie dataset on Kaggle."""
import csv, io, re, struct, sys, zipfile
from pathlib import Path
csv.field_size_limit(5000000)
values = ("none", "mild", "moderate", "severe")
index = {}
with zipfile.ZipFile(sys.argv[1]) as archive:
    with io.TextIOWrapper(archive.open("imdb_movies_1920_2026.csv"), encoding="utf-8-sig") as stream:
        for row in csv.DictReader(stream):
            key = row["imdb_id"]
            label = row["sex_nudity_severity"].strip().lower()
            if re.fullmatch(r"tt[0-9]{7,8}",key) and label in values:
                index[int(key[2:])] = 4 | values.index(label)
assert index[114709]==4 and index[1270797]==5
out=Path(__file__).resolve().parents[1]/"launcher/app/src/main/assets/parents-guide.bin"
out.write_bytes(b"".join(struct.pack(">I", (k<<3)|index[k]) for k in sorted(index)))
print("Movies",len(index))
