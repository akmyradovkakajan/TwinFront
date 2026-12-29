package com.twinfront.frontend.assets;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.JsonNode;
import com.twinfront.shared.protocol.Frames;
import javax.imageio.ImageIO;
import javax.sound.sampled.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/** FR-080: content-addressed local inventory, independently enforced P0 roster, fail closed. */
public final class AssetManifest {
    public static final String MANIFEST="assets/asset-manifest.json", VERSION="assets/asset-manifest.version";
    private static final int MAX_BYTES=32*1024*1024;
    private static final String REVIEW_SCOPE="Lords Of Kings course project and team-approved submission/distribution";
    private static final Set<String> AUDIO=Set.of("audio/menu.wav","audio/confirm.wav","audio/sword.wav",
            "audio/arrow.wav","audio/cannon.wav","audio/construction.wav","audio/gather.wav","audio/result.wav","audio/collapse.wav");
    private static final String MENU_ART="ui/art/frontier.png";
    private static final int[] DEGREES={0,90,180,270};
    private static final int[] UNIT_DEGREES={0,45,90,135,180,225,270,315};
    private static final List<String> CORE=List.of("keep","barracks","wall","tower","stable","siegeWorkshop");
    private static final Map<String,List<String>> UNITS=Map.of(
            "ottoman",List.of("worker","swordsman","horseArcher","artillery","sultan"),
            "byzantine",List.of("worker","swordsman","archer","artillery","emperor"));
    @FunctionalInterface public interface Source { InputStream open(String path) throws IOException; }
    private final Source source;
    private record Expected(String category,String faction,String type,String direction,String state,String priority,String role) {
        boolean required(boolean official){return priority.equals("P0")&&(official||!role.equals("DIRECTIONAL"));}
        boolean p0Direction(){return priority.equals("P0")&&role.equals("DIRECTIONAL");}
    }
    public record Result(String version,boolean development,int p0Directions,int files) {
        public String status(){return development?"DEVELOPMENT assets verified ("+p0Directions+"/128 P0 directions); not official release."
                :"Official assets verified (128/128 P0 directions).";}
    }
    public AssetManifest(){this(path->AssetManifest.class.getClassLoader().getResourceAsStream(path));}
    public AssetManifest(Source source){this.source=Objects.requireNonNull(source);}
    public static boolean developmentEnabled(){
        return "1".equals(System.getenv("LOK_ALLOW_DEVELOPMENT_ASSETS"))
                || Boolean.getBoolean("lords.assets.allowDevelopment");
    }
    public String localVersion()throws IOException{
        return new String(readRequired(VERSION,256),StandardCharsets.UTF_8).trim();
    }

    public Result verify(String expectedVersion,boolean allowDevelopment)throws IOException{
        // Bound work so a slow validation fails safely instead of confirming an expired loading round.
        final long start=System.nanoTime();
        if(expectedVersion==null||!expectedVersion.matches("LOK-(?:ASSET|DEV)-[0-9a-f]{64}"))
            throw new IOException("Server assetManifestVersion is not a content-addressed version (TEST_ONLY is not accepted).");
        if(!expectedVersion.equals(localVersion()))throw new IOException("Asset manifest version differs from server.");
        byte[] bytes=normalize(readRequired(MANIFEST,2*1024*1024));
        JsonNode root=Frames.JSON.reader().with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).readTree(bytes);
        if(!root.isObject()||root.path("schemaVersion").asInt(-1)!=3
                ||!root.path("supplemental").isArray()||!REVIEW_SCOPE.equals(root.path("reviewScope").asText())
                ||!root.path("entries").isArray()||!root.path("directions").equals(Frames.JSON.valueToTree(List.of(0,90,180,270)))
                ||!root.path("unitDirections").equals(Frames.JSON.valueToTree(List.of(0,45,90,135,180,225,270,315))))
            throw new IOException("Invalid manifest schema.");
        String profile=root.path("profile").asText();
        boolean official="OFFICIAL".equals(profile);
        if(!official&&!"DEVELOPMENT".equals(profile))throw new IOException("Unknown asset profile.");
        String calculated=(official?"LOK-ASSET-":"LOK-DEV-")+sha256(bytes);
        if(!calculated.equals(expectedVersion))throw new IOException("Asset manifest SHA-256 mismatch.");
        if(!official&&!allowDevelopment)throw new IOException("Development assets are disabled; complete official P0 art or enable local development explicitly.");
        Map<String,Expected> required=expected();
        Set<String> seen=new HashSet<>();
        Map<String,Set<String>> groups=new HashMap<>();
        int p0=0,files=0;
        // First check manifest completeness/schema before reading large images.
        for(JsonNode row:root.path("entries")){
            String path=row.path("path").asText("");
            Expected e=required.get(path);
            if(e==null||!seen.add(path))throw new IOException("Unknown/duplicate manifest path.");
            if(!e.category.equals(row.path("category").asText())
                    ||!e.faction.equals(row.path("factionId").asText())
                    ||!e.type.equals(row.path("type").asText())
                    ||!e.direction.equals(row.path("direction").asText())
                    ||!e.state.equals(row.path("state").asText())
                    ||!e.priority.equals(row.path("priority").asText())
                    ||!e.role.equals(row.path("role").asText()))throw new IOException("Asset metadata mismatch: "+path);
            for(String k:List.of("author","source","license","purpose"))
                if(!row.path(k).isTextual()||row.path(k).asText().isBlank())throw new IOException("Missing "+k+": "+path);
            if(!row.path("rightsReviewed").isBoolean()||!row.path("directionReviewed").isBoolean())
                throw new IOException("Missing review flags: "+path);
            String anchor=e.category.equals("terrain")?"TERRAIN_TEXTURE":e.state.equals("ATLAS")?"CELL_BOTTOM_CENTER":"BOTTOM_CENTER";
            int padding=e.category.equals("units")&&e.role.equals("DIRECTIONAL")?(e.state.equals("ATLAS")?16:32)
                    :e.category.equals("units")&&e.state.equals("ATLAS")?4:0;
            if(!anchor.equals(row.path("anchor").path("mode").asText())||row.path("anchor").path("paddingPx").asInt(-1)!=padding)
                throw new IOException("Anchor metadata mismatch: "+path);
            String status=row.path("status").asText();
            if("MISSING".equals(status)){
                if(e.required(official))throw new IOException("Required P0 asset missing: "+path);
                if(official&&!row.path("reviewedSha256").asText().isEmpty())throw new IOException("Previously approved asset missing: "+path);
                if(row.path("width").asInt(-1)!=0||row.path("height").asInt(-1)!=0||!row.path("sha256").asText().isEmpty())
                    throw new IOException("Invalid missing entry: "+path);
                try(InputStream in=source.open("assets/"+path)){
                    if(in!=null)throw new IOException("Undeclared new asset; regenerate manifest: "+path);
                }
            }else if("PRESENT".equals(status)){
                if(!row.path("sha256").asText().matches("[0-9a-f]{64}")||!validSize(row.path("width").asInt())||!validSize(row.path("height").asInt()))
                    throw new IOException("Invalid dimensions/hash: "+path);
                if(official)verifyReview(row,e.role.equals("DIRECTIONAL"),path);
                if(e.p0Direction())p0++;
            }else throw new IOException("Invalid asset status: "+path);
        }
        if(!seen.equals(required.keySet()))throw new IOException("Manifest does not enumerate the complete SRS asset roster.");
        if(official&&p0!=128)throw new IOException("Official requires 128 P0 directional images.");
        for(JsonNode row:root.path("entries")){
            if(!"PRESENT".equals(row.path("status").asText()))continue;
            if(Thread.currentThread().isInterrupted()||System.nanoTime()-start>25_000_000_000L)
                throw new IOException("Asset validation timed out.");
            String path=row.path("path").asText();
            Expected e=required.get(path);
            byte[] data=readRequired("assets/"+path,MAX_BYTES);
            if(!row.path("sha256").asText().equals(sha256(data)))throw new IOException("Asset SHA-256 mismatch: "+path);
            BufferedImage image=decode(data,row,e,path);
            if(official&&e.role.equals("DIRECTIONAL")){
                // Compare decoded pixels, not only file hashes (metadata-only copies are also duplicates).
                String group=e.category+"/"+e.faction+"/"+e.type+"/"+e.state;
                if(!groups.computeIfAbsent(group,k->new HashSet<>()).add(pixelHash(image)))
                    throw new IOException("Duplicate directional pixels: "+path);
            }
            image.flush();files++;
        }
        verifySupplemental(root.path("supplemental"),official,start);
        if(System.nanoTime()-start>25_000_000_000L)throw new IOException("Asset validation timed out.");
        return new Result(expectedVersion,!official,p0,files);
    }

    /** Approval is a recorded human attestation bound to the exact approved bytes, not a license grant. */
    private static void verifyReview(JsonNode row,boolean direction,String path)throws IOException{
        if(!row.path("rightsReviewed").isBoolean()||!row.path("rightsReviewed").asBoolean()
                ||!row.path("sha256").isTextual()
                ||!row.path("reviewedSha256").asText().equals(row.path("sha256").asText()))
            throw new IOException("Rights review absent or content changed since review: "+path);
        for(String k:List.of("source","author","license","reviewer","reviewEvidence")){
            String v=row.path(k).asText();
            if(!row.path(k).isTextual()||v.isBlank()||v.equals("Unconfirmed")||v.equals("PENDING_TEAM_CONFIRMATION"))
                throw new IOException("Rights review missing "+k+": "+path);
        }
        try{LocalDate.parse(row.path("reviewedOn").asText());}
        catch(DateTimeParseException ex){throw new IOException("Invalid review date: "+path,ex);}
        if(direction&&(!row.path("directionReviewed").isBoolean()||!row.path("directionReviewed").asBoolean()))
            throw new IOException("Direction review required: "+path);
    }

    private void verifySupplemental(JsonNode entries,boolean official,long start)throws IOException{
        var seen=new HashSet<String>();
        for(JsonNode row:entries){
            if(Thread.currentThread().isInterrupted()||System.nanoTime()-start>25_000_000_000L)
                throw new IOException("Asset validation timed out.");
            String path=row.path("path").asText();
            boolean art=MENU_ART.equals(path);
            if((!art&&!AUDIO.contains(path))||!seen.add(path)
                    ||!(art?"MENU_ART":"AUDIO").equals(row.path("role").asText()))
                throw new IOException("Unknown/duplicate supplemental asset: "+path);
            if(!row.path("sha256").asText().matches("[0-9a-f]{64}")||!row.path("sizeBytes").isIntegralNumber()
                    ||row.path("sizeBytes").asLong()<=0||row.path("sizeBytes").asLong()>MAX_BYTES)
                throw new IOException("Invalid supplemental size/hash: "+path);
            if(official)verifyReview(row,false,path);
            byte[] bytes=readRequired(path,MAX_BYTES);
            if(bytes.length!=row.path("sizeBytes").asLong()||!sha256(bytes).equals(row.path("sha256").asText()))
                throw new IOException("Supplemental asset SHA-256/size mismatch: "+path);
            if(art){
                if(!validSize(row.path("width").asInt())||!validSize(row.path("height").asInt()))
                    throw new IOException("Invalid menu artwork dimensions: "+path);
                // The menu illustration may be opaque RGB; unlike sprites, it needs no transparency.
                var im=decode(bytes,row,new Expected("terrain","COMMON","menu","NONE","BASE","P0","COMMON"),path);
                im.flush();
            }else{
                try(AudioInputStream stream=AudioSystem.getAudioInputStream(new ByteArrayInputStream(bytes))){
                    var f=stream.getFormat();
                    long frames=stream.getFrameLength();
                    if(!AudioFormat.Encoding.PCM_SIGNED.equals(f.getEncoding())||f.isBigEndian()||f.getChannels()!=2
                            ||f.getSampleSizeInBits()!=16||f.getSampleRate()!=44100||f.getFrameSize()!=4
                            ||frames<=0||frames>44100L*120||frames!=row.path("frames").asLong()
                            ||row.path("sampleRate").asInt()!=44100||row.path("channels").asInt()!=2
                            ||row.path("bitsPerSample").asInt()!=16)
                        throw new IOException("Invalid PCM WAV: "+path);
                    if(stream.readNBytes(Math.toIntExact(frames*4)).length!=frames*4)
                        throw new IOException("Truncated WAV: "+path);
                }catch(UnsupportedAudioFileException ex){throw new IOException("Unreadable WAV: "+path,ex);}
            }
        }
        if(seen.size()!=AUDIO.size()+1||!seen.contains(MENU_ART)||!seen.containsAll(AUDIO))
            throw new IOException("Incomplete menu/audio supplemental roster.");
    }

    private static boolean validSize(int n){return n>0&&n<=4096;}
    private static BufferedImage decode(byte[] b,JsonNode row,Expected e,String path)throws IOException{
        if(b.length<33||!Arrays.equals(Arrays.copyOf(b,8),new byte[]{(byte)137,80,78,71,13,10,26,10})
                ||!Arrays.equals(Arrays.copyOfRange(b,12,16),new byte[]{73,72,68,82}))
            throw new IOException("Invalid PNG: "+path);
        ByteBuffer header=ByteBuffer.wrap(b);
        int w=header.getInt(16),h=header.getInt(20);
        if(w!=row.path("width").asInt()||h!=row.path("height").asInt()||!validSize(w)||!validSize(h)||b[24]!=8)
            throw new IOException("PNG dimensions or bit depth mismatch: "+path);
        boolean sprite=!e.category.equals("terrain");
        if(sprite&&b[25]!=6)throw new IOException("RGBA PNG required: "+path);
        if(e.category.equals("units")&&e.role.equals("DIRECTIONAL")&&
                (e.state.equals("ATLAS")?(w!=1024||h!=1024):(w!=512||h!=512)))
            throw new IOException("Directional unit atlas/base dimensions incompatible with renderer: "+path);
        if(e.category.equals("units")&&e.state.equals("ATLAS")&&(w!=1024||h!=1024))
            throw new IOException("Invalid atlas dimensions: "+path);
        BufferedImage im;
        try(var stream=new MemoryCacheImageInputStream(new ByteArrayInputStream(b))){
            var readers=ImageIO.getImageReadersByFormatName("PNG");
            if(!readers.hasNext())throw new IOException("PNG decoder missing");
            var reader=readers.next();
            try{reader.setInput(stream,true,true);im=reader.read(0);}
            finally{reader.dispose();}
        }catch(IOException|RuntimeException ex){throw new IOException("Unreadable PNG: "+path);}
        if(im==null||im.getWidth()!=w||im.getHeight()!=h)throw new IOException("Unreadable PNG: "+path);
        if(sprite){
            if(!im.getColorModel().hasAlpha())throw new IOException("PNG alpha channel missing: "+path);
            boolean transparent=false,visible=false;
            for(int y=0;y<h&&!(transparent&&visible);y++)for(int x=0;x<w&&!(transparent&&visible);x++){
                int a=im.getRGB(x,y)>>>24;
                if(a==0)transparent=true;
                if(a!=0)visible=true;
            }
            if(!transparent||!visible)throw new IOException("Sprite must contain visible and transparent pixels: "+path);
        }
        return im;
    }
    private byte[] readRequired(String path,int max)throws IOException{
        try(InputStream in=source.open(path)){
            if(in==null)throw new IOException("Asset missing: "+path);
            byte[] b=in.readNBytes(max+1);
            if(b.length==0||b.length>max)throw new IOException("Asset empty or too large: "+path);
            return b;
        }
    }
    private static byte[] normalize(byte[] bytes){
        // Git autocrlf must not change a content-addressed manifest.
        ByteArrayOutputStream out=new ByteArrayOutputStream(bytes.length);
        for(int i=0;i<bytes.length;i++){if(bytes[i]==13&&i+1<bytes.length&&bytes[i+1]==10)continue;out.write(bytes[i]);}
        return out.toByteArray();
    }
    private static MessageDigest digest(){
        try{return MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException ex){throw new AssertionError(ex);}
    }
    public static String sha256(byte[] bytes){return HexFormat.of().formatHex(digest().digest(bytes));}
    private static String pixelHash(BufferedImage im){
        var d=digest();var row=ByteBuffer.allocate(im.getWidth()*4);
        d.update(ByteBuffer.allocate(8).putInt(im.getWidth()).putInt(im.getHeight()).array());
        for(int y=0;y<im.getHeight();y++){
            row.clear();for(int x=0;x<im.getWidth();x++)row.putInt(im.getRGB(x,y));
            d.update(row.array());
        }
        return HexFormat.of().formatHex(d.digest());
    }
    private static Map<String,Expected> expected(){
        Map<String,Expected> m=new HashMap<>();
        for(var faction:UNITS.entrySet()){
            String f=faction.getKey();
            for(String u:faction.getValue()){
                add(m,"units",f,u,"NEUTRAL","BASE","P0","FALLBACK","");
                add(m,"units",f,u,"NEUTRAL","ATLAS","P1","FALLBACK","_anim");
                for(String state:List.of("walk","action"))for(int n=0;n<2;n++)
                    add(m,"units",f,u,"NEUTRAL",state.toUpperCase(Locale.ROOT)+n,"P1","FALLBACK","_"+state+"_"+n);
                for(int d:UNIT_DEGREES){
                    add(m,"units",f,u,""+d,"BASE","P0","DIRECTIONAL","_"+d);
                    add(m,"units",f,u,""+d,"ATLAS","P1","DIRECTIONAL","_anim_"+d);
                }
            }
            for(String b:CORE)building(m,f,b,"P0");
            for(String b:List.of(f.equals("ottoman")?"mosque":"church","blacksmith","marketplace","residentialHouse"))building(m,f,b,"P1");
            building(m,f,"gate","P2");
        }
        for(String t:List.of("grass","forest","rock","water","bridge","farm","soil"))add(m,"terrain","",t,"NONE","BASE","P0","COMMON","");
        for(String r:List.of("wood","stone","food","gold","iron","tree","boulder"))add(m,"resources","",r,"NONE","BASE","P0","COMMON","");
        return m;
    }
    private static void building(Map<String,Expected> m,String f,String b,String priority){
        add(m,"buildings",f,b,"NEUTRAL","BASE",priority,"FALLBACK","");
        for(int d:DEGREES)add(m,"buildings",f,b,""+d,"BASE",priority,"DIRECTIONAL","_"+d);
    }
    private static void add(Map<String,Expected> m,String c,String f,String t,String d,String s,String p,String r,String suffix){
        m.put(c+"/"+(f.isEmpty()?"":f+"/")+t+suffix+".png",new Expected(c,f.isEmpty()?"COMMON":f.toUpperCase(Locale.ROOT),t,d,s,p,r));
    }
}
