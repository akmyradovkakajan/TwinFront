#!/usr/bin/env python3
"""Generate deterministic, content-addressed asset inventory. Python 3 stdlib only."""
import argparse, hashlib, json, pathlib, struct, sys

CLIENT = pathlib.Path(__file__).resolve().parents[1]
DIRECTIONS = (0, 90, 180, 270)
UNIT_DIRECTIONS = tuple(range(0, 360, 45))
UNITS = {"ottoman": ("worker", "swordsman", "horseArcher", "artillery", "sultan"),
         "byzantine": ("worker", "swordsman", "archer", "artillery", "emperor")}
CORE = ("keep", "barracks", "wall", "tower", "stable", "siegeWorkshop")
TERRAIN = ("grass", "forest", "rock", "water", "bridge", "farm", "soil")
RESOURCES = ("wood", "stone", "food", "gold", "iron", "tree", "boulder")
def rows():
    def row(category, faction, kind, direction, state, priority, role, suffix="", padding=0):
        path = f"{category}/{faction+'/' if faction else ''}{kind}{suffix}.png"
        return dict(path=path, category=category, factionId=faction.upper() or "COMMON",
                    type=kind, direction=str(direction), state=state, priority=priority, role=role,
                    anchor={"mode":"CELL_BOTTOM_CENTER" if state=="ATLAS" else "BOTTOM_CENTER",
                            "paddingPx":padding} if category!="terrain" else {"mode":"TERRAIN_TEXTURE","paddingPx":0})
    for faction, units in UNITS.items():
        for kind in units:
            yield row("units",faction,kind,"NEUTRAL","BASE","P0","FALLBACK")
            yield row("units",faction,kind,"NEUTRAL","ATLAS","P1","FALLBACK","_anim",4)
            for state in ("walk","action"):
                for n in range(2):
                    yield row("units",faction,kind,"NEUTRAL",state.upper()+str(n),"P1","FALLBACK",f"_{state}_{n}")
            for deg in UNIT_DIRECTIONS:
                yield row("units",faction,kind,deg,"BASE","P0","DIRECTIONAL",f"_{deg}",32)
                yield row("units",faction,kind,deg,"ATLAS","P1","DIRECTIONAL",f"_anim_{deg}",16)
        aux = ("mosque" if faction=="ottoman" else "church","blacksmith","marketplace","residentialHouse")
        for priority, kinds in (("P0",CORE),("P1",aux),("P2",("gate",))):
            for kind in kinds:
                yield row("buildings",faction,kind,"NEUTRAL","BASE",priority,"FALLBACK")
                for deg in DIRECTIONS:
                    yield row("buildings",faction,kind,deg,"BASE",priority,"DIRECTIONAL",f"_{deg}")
    for category, kinds in (("terrain",TERRAIN),("resources",RESOURCES)):
        for kind in kinds:
            yield row(category,"",kind,"NONE","BASE","P0","COMMON")

def load_catalog(path):
    data=json.loads(path.read_text(encoding="utf-8"))
    if data.get("schemaVersion")!=1: raise ValueError("Invalid provenance catalog")
    return data["reviewedAssets"]

def png_info(data):
    if data[:8]!=b"\x89PNG\r\n\x1a\n" or data[12:16]!=b"IHDR" or len(data)<33:
        raise ValueError("not a PNG")
    w,h,depth,kind=struct.unpack(">IIBB",data[16:26])
    if not (0<w<=4096 and 0<h<=4096 and depth==8): raise ValueError("unsupported dimensions/bit depth")
    return w,h,kind

def generate(root, catalog, official):
    root=root.resolve()
    entries=[]
    for r in rows():
        p=root/r["path"]
        review=catalog.get(r["path"],{})
        r.update(source=review.get("source","Unrecorded; team provenance review required"),
                 author=review.get("author","Unconfirmed"),
                 license=review.get("license","PENDING_TEAM_CONFIRMATION"),
                 rightsReviewed=review.get("rightsReviewed",False),
                 directionReviewed=review.get("directionReviewed",False),
                 purpose=("Eight unit views" if r["category"]=="units" else "Four camera views") if r["role"]=="DIRECTIONAL" else "Development fallback" if r["role"]=="FALLBACK" else "Shared world texture/resource")
        if p.is_file():
            b=p.read_bytes()
            if len(b)>32*1024*1024: raise ValueError(f"Image too large: {r['path']}")
            w,h,kind=png_info(b)
            if r["category"]!="terrain" and kind!=6:
                raise ValueError(f"Expected RGBA PNG: {r['path']}")
            r.update(status="PRESENT",width=w,height=h,sha256=hashlib.sha256(b).hexdigest())
        else:
            r.update(status="MISSING",width=0,height=0,sha256="")
        entries.append(r)
    # Missing non-directional P0 art cannot even be used in development.
    invalid=[r["path"] for r in entries if r["priority"]=="P0" and r["role"]!="DIRECTIONAL" and r["status"]!="PRESENT"]
    if invalid: raise ValueError("Required baseline files missing: "+", ".join(invalid))
    p0=[r for r in entries if r["priority"]=="P0" and r["role"]=="DIRECTIONAL"]
    assert len(p0)==128
    present=[r for r in p0 if r["status"]=="PRESENT"]
    if official:
        problems=[]
        for r in entries:
            if r["priority"]=="P0" and r["status"]!="PRESENT":
                problems.append("missing: "+r["path"])
            if r["status"]=="PRESENT" and (not r["rightsReviewed"] or r["license"]=="PENDING_TEAM_CONFIRMATION" or r["author"]=="Unconfirmed"):
                problems.append("rights not reviewed: "+r["path"])
            if r["status"]=="PRESENT" and r["role"]=="DIRECTIONAL" and not r["directionReviewed"]:
                problems.append("direction not reviewed: "+r["path"])
        groups={}
        for r in present:
            groups.setdefault((r["category"],r["factionId"],r["type"]),set()).add(r["sha256"])
        if any(len(h)!=(8 if k[0]=="units" else 4) for k,h in groups.items()): problems.append("duplicate directional images")
        if problems: raise ValueError("OFFICIAL release denied:\n"+"\n".join(problems))
    profile="OFFICIAL" if official else "DEVELOPMENT"
    # HUD uses JavaFX primitives/text; no image files currently consumed for HUD.
    doc={"schemaVersion":2,"releaseLabel":"Lords Of Kings SRS V1.4","profile":profile,
         "directions":[0,90,180,270],"unitDirections":list(UNIT_DIRECTIONS),"entries":entries}
    body=(json.dumps(doc,ensure_ascii=False,indent=2)+"\n").encode("utf-8")
    version=("LOK-ASSET-" if official else "LOK-DEV-")+hashlib.sha256(body).hexdigest()
    return body,version,len(present),len(entries),sum(r["status"]=="PRESENT" for r in entries)

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("--assets",type=pathlib.Path,default=CLIENT/"src/main/resources/assets")
    ap.add_argument("--catalog",type=pathlib.Path,default=CLIENT/"docs/asset-provenance-v1.4.json")
    ap.add_argument("--official",action="store_true",help="Fail unless all P0 slots and actual rights/direction reviews pass")
    ap.add_argument("--check",action="store_true",help="Verify existing generated files, without overwriting")
    args=ap.parse_args()
    try:
        body,version,p0,total,present=generate(args.assets,load_catalog(args.catalog),args.official)
        manifest=args.assets/"asset-manifest.json"; vfile=args.assets/"asset-manifest.version"
        if args.check:
            if manifest.read_bytes().replace(b"\r\n",b"\n")!=body or vfile.read_text().strip()!=version:
                raise ValueError("Manifest outdated; regenerate and synchronize server/client versions")
        else:
            manifest.write_bytes(body); vfile.write_bytes((version+"\n").encode())
        print(f"{version}\nP0 directional: {p0}/128 | Present: {present}/{total}\nProfile: {'OFFICIAL' if args.official else 'DEVELOPMENT'}")
    except (OSError,ValueError,KeyError) as e:
        print(str(e),file=sys.stderr); return 1
    return 0

if __name__=="__main__": sys.exit(main())
