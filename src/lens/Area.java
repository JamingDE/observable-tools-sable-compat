package lens;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** One consistent sample of loaded positions. Never request chunks from the server. */
final class Area {
    final List<Report.Item> items=new ArrayList<>();
    final Map<Report.Item,WorldPoint> points=new IdentityHashMap<>();
    final int radius;
    double blocks,entities,ships;
    int chunks;
    List<List<Report.Item>> machines;

    boolean archived;
    Area(Report report,boolean snapshot){
        if(snapshot){
            archived=true;
            radius=report.radius;
            Set<ChunkPos> occupied=new HashSet<>();
            for(var item:report.items){
                var loc=report.location(item);
                if(loc==null||!loc.nearby())continue;
                items.add(item);
                points.put(item,loc.point());
                occupied.add(new ChunkPos(loc.point().pos()));
                if(item.block())blocks+=item.us();else entities+=item.us();
                if(loc.point().ship())ships+=item.us();
            }
            chunks=occupied.size();
            return;
        }
        var mc=Minecraft.getInstance();
        radius=mc.options.getEffectiveRenderDistance();
        var level=mc.level;
        var c=SubLevelContainer.getContainer(level);
        if(c==null)return;
        var center=mc.player.chunkPosition();
        Set<ChunkPos> occupied=new HashSet<>();
        var dim=level.dimension().location().toString();
        for(var e:report.items){
            if(!dim.equals(e.dim()))continue;
            var point=WorldPoint.resolve(e);
            if(point.pos()==null)continue;
            var chunk=new ChunkPos(point.pos());
            if(!ChunkTrackingView.isInViewDistance(center.x,center.z,radius,chunk.x,chunk.z))continue;
            var worldChunk=level.getChunkSource().getChunk(chunk.x,chunk.z,ChunkStatus.FULL,false);
            if(worldChunk==null)continue;
            var storage=point.ship()?c.getChunk(new ChunkPos(e.pos())):worldChunk;
            if(storage==null||e.block()&&storage.getBlockState(e.pos()).isAir())continue;
            if(!e.block()&&e.entityId()!=null){
                var live=level.getEntity(e.entityId());
                if(live==null||live.isRemoved()||!BuiltInRegistries.ENTITY_TYPE.getKey(live.getType()).toString().equals(e.type()))continue;
            }
            items.add(e);
            points.put(e,point);
            occupied.add(chunk);
            if(e.block())blocks+=e.us();else entities+=e.us();
            if(point.ship())ships+=e.us();
        }
        chunks=occupied.size();
    }
    Area(Report report){this(report,false);}
    double total(){return blocks+entities;}
    List<List<Report.Item>> machines(){
        if(archived&&machines==null)machines=Machines.find(items);
        if(machines==null){
            machines=new ArrayList<>();
            var c=SubLevelContainer.getContainer(Minecraft.getInstance().level);
            Map<Object,List<Report.Item>> spaces=new LinkedHashMap<>();
            for(var e:items)if(e.block()){
                Object key=points.get(e).ship()?WorldPoint.ship(c,e.pos()):this;
                spaces.computeIfAbsent(key,k->new ArrayList<>()).add(e);
            }
            for(var group:spaces.values())machines.addAll(Machines.find(group));
        }
        return machines;
    }
}
