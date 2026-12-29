#!/usr/bin/env python3
"""Generate deterministic, content-addressed asset inventory. Python 3 stdlib only."""
import argparse, hashlib, json, pathlib, struct, sys, wave, io, datetime

CLIENT = pathlib.Path(__file__).resolve().parents[1]
DIRECTIONS = (0, 90, 180, 270)
UNIT_DIRECTIONS = tuple(range(0, 360, 45))
UNITS = {"ottoman": ("worker", "swordsman", "horseArcher", "artillery", "sultan"),
         "byzantine": ("worker", "swordsman", "archer", "artillery", "emperor")}
CORE = ("keep", "barracks", "wall", "tower", "stable", "siegeWorkshop")
TERRAIN = ("grass", "forest", "rock", "water", "bridge", "farm", "soil")
RESOURCES = ("wood", "stone", "food", "gold", "iron", "tree", "boulder")
SUPPLEMENTAL = {"ui/art/frontier.png": "MENU_ART", **{"audio/"+n+".wav":"AUDIO" for n in
    ("menu","confirm","sword","arrow","cannon","construction","gather","result","collapse")}}
REVIEW_SCOPE = "Lords Of Kings course project and team-approved submission/distribution"

def review_fields(review):
    return dict(source=review.get("source","Unrecorded; team provenance review required"),
                author=review.get("author","Unconfirmed"),
                license=review.get("license","PENDING_TEAM_CONFIRMATION"),
                rightsReviewed=review.get("rightsReviewed",False),
                directionReviewed=review.get("directionReviewed",False),
                reviewedSha256=review.get("reviewedSha256",""),
                reviewer=review.get("reviewer",""),
                reviewedOn=review.get("reviewedOn",""),
                reviewEvidence=review.get("reviewEvidence",""))

def require_review(row, direction=False):
    for k in ("author","source","license","reviewer","reviewEvidence"):
        v=row.get(k)
        if not isinstance(v,str) or not v.strip() or v in ("Unconfirmed","PENDING_TEAM_CONFIRMATION"):
            raise ValueError("Missing approved "+k+": "+row["path"])
    if row.get("rightsReviewed") is not True or row.get("reviewedSha256")!=row.get("sha256"):
        raise ValueError("Rights review absent or asset changed since review: "+row["path"])
    if direction and row.get("directionReviewed") is not True:
        raise ValueError("Direction review required: "+row["path"])
    try: datetime.date.fromisoformat(row.get("reviewedOn",""))
    except (ValueError,TypeError): raise ValueError("Invalid review date: "+row["path"])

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
    return data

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
        review=catalog["reviewedAssets"].get(r["path"],{})
        r.update(review_fields(review))
        r["purpose"]=("Eight unit views" if r["category"]=="units" else "Four camera views") if r["role"]=="DIRECTIONAL" else "Development fallback" if r["role"]=="FALLBACK" else "Shared world texture/resource"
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
    supplemental=[]
    for path,role in SUPPLEMENTAL.items():
        p=root.parent/path
        r=dict(path=path,role=role)
        r.update(review_fields(catalog.get("supplementalAssets",{}).get(path,{})))
        if not p.is_file(): raise ValueError("Missing runtime resource: "+path)
        data=p.read_bytes()
        if not 0<len(data)<=32*1024*1024: raise ValueError("Invalid resource size: "+path)
        r.update(sizeBytes=len(data),sha256=hashlib.sha256(data).hexdigest())
        if role=="MENU_ART":
            w,h,_=png_info(data); r.update(width=w,height=h)
        else:
            with wave.open(io.BytesIO(data),"rb") as w:
                if (w.getnchannels(),w.getsampwidth(),w.getframerate(),w.getcomptype())!=(2,2,44100,"NONE"):
                    raise ValueError("Expected PCM16 stereo 44.1kHz: "+path)
                n=w.getnframes()
                if not 0<n<=44100*120 or len(w.readframes(n))!=n*4: raise ValueError("Truncated/invalid WAV: "+path)
                r.update(sampleRate=44100,channels=2,bitsPerSample=16,frames=n)
        supplemental.append(r)
    if official:
        problems=[]
        for r in entries:
            if r["status"]!="PRESENT":
                if r["priority"]=="P0" or r["reviewedSha256"]: problems.append("missing approved/required: "+r["path"])
                continue
            try: require_review(r,r["role"]=="DIRECTIONAL")
            except ValueError as ex: problems.append(str(ex))
        for r in supplemental:
            try: require_review(r)
            except ValueError as ex: problems.append(str(ex))
        groups={}
        for r in entries:
            if r["status"]=="PRESENT" and r["role"]=="DIRECTIONAL":
                group=groups.setdefault((r["category"],r["factionId"],r["type"],r["state"]),set())
                if r["sha256"] in group: problems.append("duplicate directional image: "+r["path"])
                group.add(r["sha256"])
        if problems: raise ValueError("OFFICIAL release denied:\n"+"\n".join(problems))
    profile="OFFICIAL" if official else "DEVELOPMENT"
    doc={"schemaVersion":3,"releaseLabel":"Lords Of Kings SRS V1.4 + confirmed eight-direction update","profile":profile,
         "directions":[0,90,180,270],"unitDirections":list(UNIT_DIRECTIONS),
         "reviewScope":REVIEW_SCOPE,"entries":entries,"supplemental":supplemental}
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
        manifest=args.assets/"asset-manifest.json"; vfile=args.assets/"asset-manifest.version"
        official=args.official or (args.check and json.loads(manifest.read_text(encoding="utf-8")).get("profile")=="OFFICIAL")
        body,version,p0,total,present=generate(args.assets,load_catalog(args.catalog),official)
        if args.check:
            if manifest.read_bytes().replace(b"\r\n",b"\n")!=body or vfile.read_text().strip()!=version:
                raise ValueError("Manifest outdated; regenerate and synchronize server/client versions")
        else:
            manifest.write_bytes(body); vfile.write_bytes((version+"\n").encode())
        print(f"{version}\nP0 directional: {p0}/128 | Present: {present}/{total} | Supplemental: {len(SUPPLEMENTAL)}/{len(SUPPLEMENTAL)}\nProfile: {'OFFICIAL' if official else 'DEVELOPMENT'}")
    except (OSError,ValueError,KeyError,wave.Error,TypeError) as e:
        print(str(e),file=sys.stderr); return 1
    return 0

if __name__=="__main__": sys.exit(main())
