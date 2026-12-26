package lens;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import observable.server.ProfilingData;
import xaero.hud.minimap.BuiltInHudModules;

final class History {
    private static final Gson JSON=new GsonBuilder().registerTypeAdapter(BlockPos.class,
        (JsonSerializer<BlockPos>)(p,t,c)->new JsonPrimitive(p.asLong())).registerTypeAdapter(BlockPos.class,
        (JsonDeserializer<BlockPos>)(p,t,c)->BlockPos.of(p.getAsLong())).create();
    private static final ExecutorService IO=Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("Sable Observable history").factory());
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("MMM d  HH:mm:ss",Locale.ROOT);
    static final List<Report> runs=new ArrayList<>();
    static String warning="";
    static ProfilingData last;
    static Report current;
    static CompletableFuture<List<Report>> loading;
    static Path game(){return Minecraft.getInstance().gameDirectory.toPath().toAbsolutePath().normalize();}
    static Path root(){return game().resolve("xaero/minimap");}
    static Path directory(){return game().resolve("sable-observable/history");}
    static String title(Report r){
        return DATE.format(Instant.ofEpochMilli(r.date).atZone(ZoneId.systemDefault()))+"  /  "+r.world;
    }
    static List<Path> files(Path folder,String pattern)throws IOException{
        if(!Files.isDirectory(folder))return List.of();
        try(var stream=Files.list(folder)){
            return stream.filter(p->p.getFileName().toString().matches(pattern)).sorted(Comparator.reverseOrder()).toList();
        }
    }
    static void start(){
        if(loading!=null)return;
        loading=CompletableFuture.supplyAsync(()->{
            var loaded=new ArrayList<Report>();
            try{
                var paths=files(directory(),"[0-9]+[.]json[.]gz");
                for(var path:paths){
                    if(loaded.size()==3)break;
                    try(var reader=new InputStreamReader(new GZIPInputStream(Files.newInputStream(path)),StandardCharsets.UTF_8)){
                        var r=JSON.fromJson(reader,Report.class);
                        if(r!=null&&r.date>0)loaded.add(r);
                    }catch(Exception e){log(e);}
                }
                // Older exports have no trusted world or ship transform. Keep them read-only.
                for(var path:files(game().resolve("observable_profiles"),"[0-9.-]+[.]json")){
                    if(loaded.size()==3)break;
                    try(var reader=Files.newBufferedReader(path)){
                        long date=LocalDateTime.parse(path.getFileName().toString().replace(".json",""),
                            DateTimeFormatter.ofPattern("yyyy-MM-dd--HH.mm.ss")).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
                        if(loaded.stream().anyMatch(r->Math.abs(r.date-date)<5000))continue;
                        var r=Report.parse(JsonParser.parseReader(reader).getAsJsonObject(),"Legacy export");
                        r.date=date;r.world="Legacy export";loaded.add(r);
                    }catch(Exception e){log(e);}
                }
            }catch(Exception e){log(e);}
            return loaded;
        },IO);
        loading.thenAcceptAsync(list->{
            for(var r:list)if(runs.size()<3&&runs.stream().noneMatch(a->Math.abs(a.date-r.date)<1000))runs.add(r);
        },Minecraft.getInstance());
    }
    static void log(Throwable e){System.getLogger("Sable Observable").log(System.Logger.Level.WARNING,"Report history",e);}
    static void capture(){
        var mc=Minecraft.getInstance();
        if(mc.level==null||mc.player==null)return;
        var data=observable.Observable.INSTANCE.getRESULTS();
        if(data==null||data==last||!Lens.current())return;
        last=data;
        try{
            var r=Report.local(data);
            r.date=System.currentTimeMillis();
            r.dimension=mc.level.dimension().location().toString();
            r.world=mc.getCurrentServer()!=null?mc.getCurrentServer().name:
                mc.getSingleplayerServer()!=null?mc.getSingleplayerServer().getWorldData().getLevelName():"Local world";
            route(r);
            var area=new Area(r);
            r.radius=area.radius;
            for(var item:r.items){
                var p=area.points.get(item);
                boolean nearby=p!=null;
                if(!nearby)p=WorldPoint.resolve(item);
                if(p.pos()!=null){
                    long chunk=new ChunkPos(p.pos()).toLong();
                    r.claims.computeIfAbsent(chunk,k->Bases.lookup(r.dimension,k));
                }
                r.locations.add(new Report.Location(p,nearby,nearby?WorldPoint.blockName(item):item.type()));
            }
            current=r;
            runs.addFirst(r);
            while(runs.size()>3)runs.removeLast();
            IO.execute(()->write(r));
        }catch(Exception e){log(e);warning="Capture failed • see log";}
    }
    static void route(Report r){
        try{
            var session=BuiltInHudModules.MINIMAP.getCurrentSession();
            var world=session==null?null:session.getWorldManager().getCurrentWorld();
            if(world==null||!r.dimension.equals(world.getDimId().location().toString()))return;
            var file=session.getWorldManagerIO().getWorldFile(world).toAbsolutePath().normalize();
            if(file.startsWith(root())){
                r.waypointFile=root().relativize(file).toString();
                r.waypointSet=world.getCurrentWaypointSetId();
            }
        }catch(Exception e){log(e);}
    }
    static void write(Report r){
        try{
            var dir=Files.createDirectories(directory());
            var tmp=dir.resolve(r.date+".tmp");
            try(var out=new OutputStreamWriter(new GZIPOutputStream(Files.newOutputStream(tmp)),StandardCharsets.UTF_8)){
                JSON.toJson(r,out);
            }
            Files.move(tmp,dir.resolve(r.date+".json.gz"),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            for(var old:files(dir,"[0-9]+[.]json[.]gz").stream().skip(3).toList())Files.deleteIfExists(old);
        }catch(Exception e){log(e);Minecraft.getInstance().execute(()->warning="Could not save history • see log");}
    }
    static String waypoint(Report report,Report.Item item){
        var loc=report.location(item);
        if(loc==null||loc.point().pos()==null||report.waypointFile==null)return "No saved world position";
        if(Minecraft.getInstance().level!=null){
            var active=new Report();active.dimension=report.dimension;route(active);
            if(!report.waypointFile.equals(active.waypointFile))return "Use the title screen or join the original world";
            return WorldPoint.save(item,loc.point());
        }
        try{
            Path file=root().resolve(report.waypointFile).normalize();
            if(!file.startsWith(root())||!file.toString().endsWith(".txt")||Files.isSymbolicLink(file)
                ||!file.getParent().toRealPath().startsWith(root().toRealPath()))return "Xaero world directory unavailable";
            var p=loc.point().pos();
            String set=report.waypointSet;
            if(set==null||set.matches("(?s).*[:\\r\\n].*")||!loc.name().matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))return "Invalid waypoint metadata";
            String entry="waypoint:"+loc.name().replace(":","§§")+":O:"+p.getX()+":"+p.getY()+":"+p.getZ()+":11:false:0:"+set+":false:0:0:false";
            String old=Files.exists(file)?Files.readString(file):"";
            if(old.lines().anyMatch(entry::equals))return "Waypoint already saved";
            Path tmp=Files.createTempFile(file.getParent(),"sable-observable-", ".tmp");
            try{
                Files.writeString(tmp,old+(old.isEmpty()||old.endsWith("\n")?"":"\n")+entry+"\n");
                Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            }finally{Files.deleteIfExists(tmp);}
            return "Saved "+loc.name()+" at "+p.toShortString();
        }catch(Exception e){log(e);return "Could not save Xaero waypoint";}
    }
}
