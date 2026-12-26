package lens;

import com.google.gson.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.BlockPos;
import observable.server.ProfilingData;

final class Report {
    record Item(String dim,String type,BlockPos pos,boolean block,Integer entityId,double us,int ticks){}
    record Line(String title,String detail){}
    final List<Item> items=new ArrayList<>();
    final List<Line> info=new ArrayList<>(), traces=new ArrayList<>();
    long date;
    String dimension,world,waypointFile,waypointSet;
    int radius;
    record Location(WorldPoint point,boolean nearby,String name){}
    final List<Location> locations=new ArrayList<>();
    final Map<Long,Bases.Claim> claims=new HashMap<>();
    transient Map<Item,Location> lookup;
    Location location(Item item){
        if(lookup==null){
            lookup=new IdentityHashMap<>();
            for(int i=0;i<Math.min(items.size(),locations.size());i++)lookup.put(items.get(i),locations.get(i));
        }
        return lookup.get(item);
    }
    int ticks;
    double total;
    String source="Local scan";
    void add(String dim,String type,BlockPos pos,boolean block,Integer entityId,double rate,int samples){
        double cost=rate*samples/(1000.0*Math.max(1,ticks));
        items.add(new Item(dim,type,pos,block,entityId,cost,samples));
        total+=cost;
    }
    void finish(){
        items.sort(Comparator.comparingDouble(Item::us).reversed());
        info.addFirst(new Line("Recorded ticks",Integer.toString(ticks)));
        long blocks=items.stream().filter(Item::block).count();
        info.add(1,new Line("Block entities / entities",blocks+" / "+(items.size()-blocks)));
        info.add(2,new Line("Time per tick",String.format(Locale.ROOT,"%.3f ms",total/1000)));
        info.add(3,new Line("Source",source));
    }
    void frame(String cls,String method,int count,int depth){
        if(count>0)traces.add(new Line("  ".repeat(Math.min(12,depth))+method+"  ·  "+cls,count+" samples"));
    }
    void trace(ProfilingData.SerializedTraceMap node,int depth){
        if(node==null||depth>100)return;
        frame(node.getClassName(),node.getMethodName(),node.getCount(),depth);
        for(var child:node.getChildren())trace(child,depth+1);
    }
    static Report local(ProfilingData data){
        var r=new Report(); r.ticks=data.getTicks();
        r.trace(data.getTraces(),0);
        boolean perItem=r.traces.isEmpty();
        for(boolean block:new boolean[]{true,false})
            (block?data.getBlocks():data.getEntities()).forEach((dim,list)->{
                for(var e:list){
                    r.add(dim.toString(),e.getType(),e.getPosition(),block,e.getEntityId(),e.getRate(),e.getTicks());
                    if(perItem)r.trace(e.getTraces(),0);
                }
            });
        r.finish();return r;
    }
    void trace(JsonElement value,int depth){
        if(value==null||!value.isJsonObject()||depth>100)return;
        var n=value.getAsJsonObject();
        frame(n.get("className").getAsString(),n.get("methodName").getAsString(),n.get("count").getAsInt(),depth);
        if(n.has("children"))for(var child:n.getAsJsonArray("children"))trace(child,depth+1);
    }
    static Report fetch(String id){
        try{
            var conn=(HttpURLConnection)URI.create("https://observable.tas.sh/v1/get/"+id).toURL().openConnection();
            conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(6000);conn.setReadTimeout(18000);
            try(var in=conn.getInputStream()){
                int limit=48*1024*1024;
                byte[] bytes=in.readNBytes(limit+1);
                if(bytes.length>limit)throw new IOException("Report over 48 MiB");
                var root=JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8)).getAsJsonObject();
                return parse(root,id);
            }finally{conn.disconnect();}
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    static Report parse(JsonObject root,String id){
        var data=root.has("data")?root.getAsJsonObject("data"):root;
        var r=new Report();r.source=id;r.ticks=data.get("ticks").getAsInt();
        r.trace(data.get("traces"),0);
        boolean perItem=r.traces.isEmpty();
        for(var kind:List.of("blocks","entities"))
            for(var group:data.getAsJsonObject(kind).entrySet())
                for(var entry:group.getValue().getAsJsonArray()){
                    var e=entry.getAsJsonObject();var p=e.getAsJsonObject("position");
                    var pos=new BlockPos(p.get("x").getAsInt(),p.get("y").getAsInt(),p.get("z").getAsInt());
                    r.add(group.getKey(),e.get("type").getAsString(),pos,kind.equals("blocks"),e.has("entityId")&&!e.get("entityId").isJsonNull()?e.get("entityId").getAsInt():null,e.get("rate").getAsDouble(),e.get("ticks").getAsInt());
                    if(perItem)r.trace(e.get("traces"),0);
                }
        if(root.has("diagnostics")&&root.get("diagnostics").isJsonObject())r.diagnostics(root.getAsJsonObject("diagnostics"));
        r.finish();return r;
    }
    void diagnostics(JsonObject obj){
        for(var pair:obj.entrySet()){
            var value=pair.getValue();
            if(value.isJsonObject())diagnostics(value.getAsJsonObject());
            else for(String line:(value.isJsonPrimitive()?value.getAsString():value.toString()).split("\\R"))
                if(!line.isBlank())info.add(new Line(pair.getKey(),line.strip()));
        }
    }
}
