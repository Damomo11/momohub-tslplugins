"""Build the TSL navigation plugin from the two public map sheets."""
import sys, collections, itertools, json, struct, hashlib
from pathlib import Path
import zipfile
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parent
book = zipfile.ZipFile(sys.argv[1])
ss=[''.join(e.itertext()) for e in ET.fromstring(book.read('xl/sharedStrings.xml'))] if 'xl/sharedStrings.xml' in book.namelist() else []
def rows(n):
 for ev,r in ET.iterparse(book.open('xl/worksheets/sheet%d.xml'%n)):
  if r.tag.endswith('}row'):
   yield [ss[int(c[0].text)] if c.get("t")=="s" else ''.join(c.itertext()) for c in r]
   r.clear()

def regions(spans):
    # Union touching runs on the same or adjacent X column (four neighbors).
    parents = list(range(len(spans)))
    def find(a):
        while a != parents[a]:
            parents[a] = parents[parents[a]]
            a = parents[a]
        return a
    prev = []
    last_x = None
    for x, group in itertools.groupby(enumerate(spans), lambda e:e[1][0]):
        current = list(group)
        if last_x != x-1:
            prev = []
        j = 0
        for k, (i, (_, lo, hi)) in enumerate(current):
            if k and current[k-1][1][2]+1 >= lo:
                parents[find(i)] = find(current[k-1][0])
            while j < len(prev) and prev[j][1][2] < lo:
                j += 1
            p = j
            while p < len(prev) and prev[p][1][1] <= hi:
                parents[find(i)] = find(prev[p][0])
                p += 1
        last_x, prev = x, current
    return [find(i) for i in range(len(spans))]

meta = dict(schema=1, id="tsl-atlas", name="TSL · 结构与群系", version="1.0.0", groups=[])
dims = {"主世界":"overworld", "下界":"the_nether", "末地":"the_end"}
dest = root / (meta["id"]+".mhp")
with zipfile.ZipFile(dest, "w", zipfile.ZIP_DEFLATED, compresslevel=7) as out:
    for sheet in (1,2):
        total = 0
        groups = collections.defaultdict(list)
        for row in itertools.islice(rows(sheet),5,None):
            points = groups[tuple(row[:3])]
            count = 0
            for chunk in row[10].split(";"):
                if sheet == 1:
                    x,y,z = map(int,chunk.split(","))
                    points.append((x,y,z))
                    count += 1
                else:
                    assert row[4] == "64"
                    x, rest = chunk.split(":")
                    for span in rest.split(","):
                        limits = span.split("..")
                        lo,hi = int(limits[0]),int(limits[-1])
                        points.append((int(x),lo,hi))
                        count += hi-lo+1
            assert count == int(row[9])
            total += count
        print(sheet, len(groups), total, flush=True)
        assert total == (1069179 if sheet == 1 else 22064034)
        for (dim,name,key),points in groups.items():
            points.sort()
            if sheet == 2:
                ids = regions(points)
                data = b"".join(struct.pack(">hhhi",*p,i) for p,i in zip(points,ids))
            else:
                data = b"".join(struct.pack(">ihi",x,y,z) for x,y,z in points)
            out.writestr(str(len(meta["groups"])), data)
            meta["groups"].append(dict(dimension="minecraft:"+dims[dim],name=name,key=key,biome=sheet==2,count=len(points)))
    out.writestr("plugin.json",json.dumps(meta,ensure_ascii=False,separators=(",",":")))
entry = {k:meta[k] for k in ("id","name","version")}
entry.update(sha256=hashlib.sha256(dest.read_bytes()).hexdigest(),bytes=dest.stat().st_size)
catalog = root / "catalog.json"
entries = json.loads(catalog.read_text(encoding="utf-8")) if catalog.exists() else []
for i, item in enumerate(entries):
    if item["id"] == entry["id"]:
        entries[i] = entry
        break
else:
    entries.append(entry)
catalog.write_text(json.dumps(entries,ensure_ascii=False,indent=2)+"\n", encoding="utf-8")
print(entry)
