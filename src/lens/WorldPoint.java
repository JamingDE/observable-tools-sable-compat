package lens;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.waypoint.*;

record WorldPoint(BlockPos pos,boolean ship,String error) {
    static ClientSubLevel ship(SubLevelContainer container,BlockPos pos){
        var plot=container.getPlot(pos.getX()>>4,pos.getZ()>>4);
        return plot!=null && plot.getSubLevel() instanceof ClientSubLevel sub && !sub.isRemoved()?sub:null;
    }
    static WorldPoint resolve(Report.Item item){
        var level=Minecraft.getInstance().level;
        if(level==null||!level.dimension().location().toString().equals(item.dim()))
            return new WorldPoint(null,false,"Visit "+item.dim());
        var container=SubLevelContainer.getContainer(level);
        if(container==null)return new WorldPoint(null,false,"Waiting for Sable");
        var p=item.pos();
        if(!container.inBounds(p))return new WorldPoint(p,false,null);
        var sub=ship(container,p);
        if(sub==null)return new WorldPoint(null,true,"Sublevel unloaded");
        var v=sub.renderPose().transformPosition(Vec3.atCenterOf(p));
        if(!Double.isFinite(v.lengthSqr())||container.inBounds(BlockPos.containing(v)))
            return new WorldPoint(null,true,"No world position");
        return new WorldPoint(BlockPos.containing(v),true,null);
    }
    String label(){return error!=null?error:(ship?"Ship  ":"")+pos.toShortString();}
    static String map(WorldPoint point,Viewer parent){
        if(point.error!=null)return point.error;
        var mc=Minecraft.getInstance();
        var session=xaero.map.WorldMapSession.getCurrentSession();
        if(session==null||!session.isUsable())return "Xaero map unavailable";
        var processor=session.getMapProcessor();
        if(processor==null||processor.getMapWorld()==null)return "Waiting for Xaero";
        if(!mc.level.dimension().equals(processor.getMapWorld().getCurrentDimensionId()))
            return "Switch Xaero to the current dimension";
        var screen=new xaero.map.gui.GuiMap(parent,parent,processor,mc.getCameraEntity());
        var access=(lens.mixin.MapAccess)(Object)screen;
        lens.mixin.MapAccess.lens$attach(false);
        access.lens$reset(false);
        access.lens$x(point.pos.getX()+0.5);
        access.lens$z(point.pos.getZ()+0.5);
        mc.setScreen(screen);
        return point.label();
    }
    static String blockName(Report.Item item){
            String name=item.type();
            var level=Minecraft.getInstance().level;
            if(item.block() && level.hasChunkAt(item.pos())){
                var entity=level.getBlockEntity(item.pos());
                if(entity!=null && net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(entity.getType()).toString().equals(name))
                    name=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(entity.getBlockState().getBlock()).toString();
            }
            return name;
    }
    static String save(Report.Item item,WorldPoint point){
        if(point.error!=null)return point.error;
        var p=point.pos;
        try{
            var session=BuiltInHudModules.MINIMAP.getCurrentSession();
            var world=session==null?null:session.getWorldManager().getCurrentWorld();
            if(world==null||!Minecraft.getInstance().level.dimension().equals(world.getDimId()))
                return "Xaero world is not ready";
            boolean fresh=world.getWaypointSet(Markers.SET)==null;
            if(fresh)world.addWaypointSet(Markers.SET);
            var set=world.getWaypointSet(Markers.SET);
            String name=blockName(item);
            for(var w:set.getWaypoints())
                if(w.getName().equals(name)&&w.getX()==p.getX()&&w.getY()==p.getY()&&w.getZ()==p.getZ())
                    return "Already saved at "+p.toShortString();
            var marker=new Waypoint(p.getX(),p.getY(),p.getZ(),name,Markers.ICON,WaypointColor.AQUA,WaypointPurpose.NORMAL,false,true);
            set.add(marker);
            try{
                var io=session.getWorldManagerIO();
                Markers.record(io.getWorldFile(world),name,p,()->io.saveWorld(world));
            }
            catch(Exception ex){set.remove(marker);if(fresh)world.removeWaypointSet(Markers.SET);throw ex;}
            return "Saved to "+Markers.SET+"  /  "+p.toShortString();
        }catch(Exception ex){
            System.getLogger("Observable Lens").log(System.Logger.Level.WARNING,"Waypoint failed",ex);
            return "Xaero could not save the waypoint";
        }
    }
}
