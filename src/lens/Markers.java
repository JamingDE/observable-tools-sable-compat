package lens;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.world.MinimapWorld;
import xaero.common.minimap.waypoints.Waypoint;

final class Markers {
    static final String SET="Observable Sable Tools", ICON="OS";
    record Key(String file,String name,int x,int y,int z){}
    interface Save { void run() throws IOException; }
    private static Path index(){return History.directory().resolveSibling("waypoints.json");}
    private static List<Key> read() throws IOException {
        var list=new ArrayList<Key>();
        if(Files.exists(index()))Collections.addAll(list,new Gson().fromJson(Files.readString(index()),Key[].class));
        return list;
    }
    private static void replace(Path file,String text) throws IOException {
        Path tmp=Files.createTempFile(file.getParent(),"observable-", ".tmp");
        try{
            Files.writeString(tmp,text);
            Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(tmp);}
    }
    private static void write(List<Key> keys) throws IOException {
        Files.createDirectories(index().getParent());
        replace(index(),new Gson().toJson(keys));
    }
    static void record(Path file,String name,BlockPos p,Save save) throws IOException {
        var keys=read();
        String path=History.root().relativize(file.toAbsolutePath().normalize()).toString();
        var key=new Key(path,name,p.getX(),p.getY(),p.getZ());
        if(keys.contains(key)){save.run();return;}
        keys.add(key);
        write(keys);
        try{save.run();}
        catch(IOException|RuntimeException e){keys.remove(key);write(keys);throw e;}
    }
    private static Path checked(String path) throws IOException {
        Path file=History.root().resolve(path).normalize();
        if(!file.startsWith(History.root())||!path.endsWith(".txt")||Files.isSymbolicLink(file)
            ||!file.getParent().toRealPath().startsWith(History.root().toRealPath()))throw new IOException("Invalid waypoint path");
        return file;
    }
    private static Key parse(String file,String line){
        if(!line.startsWith("waypoint:"))return null;
        var a=line.split(":");
        if(a.length<10||!SET.equals(a[9])||!ICON.equals(a[2]))return null;
        try{return new Key(file,a[1].replace("§§",":"),Integer.parseInt(a[3]),Integer.parseInt(a[4]),Integer.parseInt(a[5]));}
        catch(NumberFormatException e){return null;}
    }
    static String offline(String path,String name,BlockPos p){
        try{
            if(!name.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))return "Invalid marker name";
            Path file=checked(path);
            String old=Files.exists(file)?Files.readString(file):"";
            var key=new Key(path,name,p.getX(),p.getY(),p.getZ());
            if(old.lines().anyMatch(line->key.equals(parse(path,line))))return "Already saved";
            String entry="waypoint:"+name.replace(":","§§")+":"+ICON+":"+p.getX()+":"+p.getY()+":"+p.getZ()+":11:false:0:"+SET+":false:0:0:false";
            record(file,name,p,()->replace(file,old+(old.isEmpty()||old.endsWith("\n")?"":"\n")+entry+"\n"));
            return "Saved to "+SET+"  /  "+p.toShortString();
        }catch(Exception e){History.log(e);return "Could not save Xaero waypoint";}
    }
    static String clear(){
        int count=0,failed=0;
        try{
            var keys=read();
            var session=BuiltInHudModules.MINIMAP.getCurrentSession();
            if(session==null&&Minecraft.getInstance().level!=null)return "Waiting for Xaero";
            var loaded=new HashMap<Path,MinimapWorld>();
            if(session!=null)for(var root:session.getWorldManager().getRootContainers())
                for(var w:root.getAllWorldsIterable())
                    loaded.put(session.getWorldManagerIO().getWorldFile(w).toAbsolutePath().normalize(),w);
            for(String path:keys.stream().map(Key::file).distinct().toList()){
                try{
                    var file=checked(path);
                    var world=loaded.get(file);
                    var owned=new HashSet<>(keys);
                    if(world!=null){
                        var set=world.getWaypointSet(SET);
                        if(set!=null){
                            var removed=new ArrayList<Waypoint>();
                            for(var w:set.getWaypoints())
                                if(ICON.equals(w.getInitials())&&owned.remove(new Key(path,w.getName(),w.getX(),w.getY(),w.getZ())))removed.add(w);
                            if(!removed.isEmpty()){
                                set.removeAll(removed);
                                try{session.getWorldManagerIO().saveWorld(world);}
                                catch(Exception e){set.addAll(removed);throw e;}
                                count+=removed.size();
                            }
                        }
                    }else if(Files.exists(file)){
                        String old=Files.readString(file);
                        var out=new StringBuilder();
                        int removed=0;
                        for(var line:old.split("(?<=\n)")){
                            if(owned.remove(parse(path,line.stripTrailing())))removed++;
                            else out.append(line);
                        }
                        if(removed>0){replace(file,out.toString());count+=removed;}
                    }
                    keys.removeIf(k->path.equals(k.file));
                }catch(Exception e){History.log(e);failed++;}
            }
            write(keys);
            return "Removed "+count+" waypoints"+(failed>0?"  /  "+failed+" files skipped":"");
        }catch(Exception e){History.log(e);return "Cleanup incomplete • see log";}
    }
}
