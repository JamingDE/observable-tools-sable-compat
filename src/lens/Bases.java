package lens;

import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.fml.ModList;
import xaero.pac.client.api.OpenPACClientAPI;

final class Bases {
    record Claim(String key,String label){}
    record Base(String name,String detail,List<Report.Item> items){}
    static final Claim UNKNOWN=new Claim("","Unclaimed / unknown");

    static Claim lookup(String dim,long chunk){
        if(ModList.get().isLoaded("openpartiesandclaims")){
            try{return Opac.read(dim,chunk);}
            catch(RuntimeException | LinkageError ignored){}
        }
        return UNKNOWN;
    }
    private static class Opac {
        static Claim read(String dim,long chunk){
            var manager=OpenPACClientAPI.get().getClaimsManager();
            var id=ResourceLocation.parse(dim);
            var claim=manager.get(id,new ChunkPos(chunk));
            if(claim==null)return UNKNOWN;
            var owner=manager.getPlayerInfo(claim.getPlayerId());
            String user=owner==null?null:owner.getPlayerUsername();
            var title=manager.getFullName(claim,id,false);
            String label=title==null?"":title.getString().strip();
            if(user!=null&&!user.isBlank()&&!label.contains(user))label=label.isEmpty()?user:label+" / "+user;
            return new Claim(claim.getPlayerId()+":"+claim.getSubConfigIndex(),label.isEmpty()?"Unnamed claim":label);
        }
    }

    // Only traverse occupied neighbours belonging to the same OPAC owner and subclaim.
    static List<Base> group(List<Report.Item> entries,java.util.function.Function<Report.Item,WorldPoint> points,
                            Map<Long,Claim> claims,String dimension,boolean live){
        Map<Long,List<Report.Item>> grid=new LinkedHashMap<>();
        Map<String,List<Report.Item>> missing=new TreeMap<>();
        for(var e:entries){
            var p=points.apply(e);
            if(p.pos()==null||!e.dim().equals(dimension)){
                missing.computeIfAbsent(e.dim()+" / Unresolved",k->new ArrayList<>()).add(e);
                continue;
            }
            long key=new ChunkPos(p.pos()).toLong();
            grid.computeIfAbsent(key,k->new ArrayList<>()).add(e);
            if(live)claims.computeIfAbsent(key,k->lookup(dimension,k));
        }
        var result=new ArrayList<Base>();
        while(!grid.isEmpty()){
            long seed=grid.keySet().iterator().next();
            var claim=claims.getOrDefault(seed,UNKNOWN);
            var queue=new ArrayDeque<Long>();
            var members=new ArrayList<Report.Item>();
            queue.add(seed);members.addAll(grid.remove(seed));
            int count=0;
            while(!queue.isEmpty()){
                var chunk=new ChunkPos(queue.remove());
                count++;
                for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
                    long k=ChunkPos.asLong(chunk.x+x,chunk.z+z);
                    if(grid.containsKey(k)&&claims.getOrDefault(k,UNKNOWN).key.equals(claim.key)){
                        queue.add(k);members.addAll(grid.remove(k));
                    }
                }
            }
            members.sort(Comparator.comparingDouble(Report.Item::us).reversed());
            var peak=new ChunkPos(seed);
            result.add(new Base(claim.label,count+" chunks  ·  "+members.size()+" entries  ·  near "+peak.x+", "+peak.z,members));
        }
        missing.forEach((name,items)->result.add(new Base(name,items.size()+" entries • no claim data",items)));
        return result;
    }
}
