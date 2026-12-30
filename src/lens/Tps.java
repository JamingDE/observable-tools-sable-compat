package lens;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Session history, owned by the client thread. No profiler requests or disk writes. */
public final class Tps {
    static final long SECOND=1_000_000_000L;
    static final int SCAN=0xffc59aff,JOIN=0xff63ebce,LEAVE=0xffffad72,WORLD=0xff82baff;
    record Sample(long start,long end,double rate,String source){}
    private static long vanillaTime,createTime,sableTime,localTime,lastWorldSample;
    private static long vanillaTicks,localTicks;
    private static int sableTick,sableCount;
    private static long sableMillis,sableStart;
    private static java.lang.reflect.Method interval;
    private static boolean unsupported;
    static int worldPackets,createPackets,snapshots;
    private static void resetTiming(){
        vanillaTime=createTime=sableTime=localTime=sableStart=lastWorldSample=0;
        sableCount=0;sableMillis=0;
    }
    record Event(long time,String name,int color){}
    static final Deque<Sample> samples=new ArrayDeque<>();
    static final Deque<Event> events=new ArrayDeque<>();
    private static final Map<UUID,String> roster=new HashMap<>();
    private static long rosterCheck;
    private static String dimension;
    private static boolean initialized,dead;

    static void clear(){
        samples.clear();events.clear();roster.clear();
        initialized=dead=false;dimension=null;resetTiming();rosterCheck=0;worldPackets=createPackets=snapshots=0;
    }
    static void event(String name,int color){
        events.addLast(new Event(System.nanoTime(),name,color));
        while(events.size()>1024)events.removeFirst();
    }
    static void serverTick(ServerTickEvent.Post e){
        if(!(e.getServer() instanceof IntegratedServer server))return;
        int ticks=server.getTickCount();
        if(ticks%5!=0)return;
        long arrival=System.nanoTime();
        Minecraft mc=Minecraft.getInstance();
        mc.execute(()->{
            if(mc.level==null||mc.getSingleplayerServer()!=server)return;
            if(localTime!=0)record(localTime,arrival,ticks-localTicks,arrival-localTime,"Integrated server");
            localTime=arrival;localTicks=ticks;
        });
    }
    private static boolean multiplayer(){
        var mc=Minecraft.getInstance();
        return mc.level!=null&&mc.getSingleplayerServer()==null;
    }
    private static void record(long start,long end,long ticks,long elapsed,String source){
        if(ticks<=0||elapsed<=0||end<=start)return;
        if(!samples.isEmpty())start=Math.max(start,samples.getLast().end());
        if(start>=end)return;
        double rate=Math.min(20,ticks*(double)SECOND/elapsed);
        samples.addLast(new Sample(start,end,rate,source));
        while(samples.size()>4096)samples.removeFirst();
    }
    public static void worldTime(long ticks){
        long now=System.nanoTime();
        Minecraft.getInstance().execute(()->{
            if(!multiplayer())return;
            worldPackets++;
            if(vanillaTime!=0&&ticks==vanillaTicks)return;
            long delta=ticks-vanillaTicks;
            if(vanillaTime!=0&&delta>0&&delta<=1200){
                if(sableTime==0||now-sableTime>SECOND)
                    record(vanillaTime,now,delta,now-vanillaTime,"World time");
                lastWorldSample=now;
            }
            vanillaTicks=ticks;vanillaTime=now;
        });
    }
    // Create 6.0.10 emits a pulse when ++serverTimer exceeds the synced interval.
    public static void createSync(){
        long now=System.nanoTime();
        Minecraft.getInstance().execute(()->onCreateSync(now));
    }
    private static void onCreateSync(long now){
        if(!multiplayer()||unsupported)return;
        createPackets++;
        if(createTime!=0&&(sableTime==0||now-sableTime>SECOND)
                &&(lastWorldSample==0||now-lastWorldSample>3*SECOND)){
            try{
                if(interval==null)interval=Class.forName("com.simibubi.create.foundation.utility.ServerSpeedProvider").getMethod("getSyncInterval");
                int ticks=((Number)interval.invoke(null)).intValue()+1;
                record(createTime,now,ticks,now-createTime,"Create sync");
            }catch(ReflectiveOperationException|RuntimeException ex){unsupported=true;History.log(ex);}
        }
        createTime=now;
    }
    // Use server-reported elapsed milliseconds, only across contiguous snapshots.
    public static void snapshot(int millis,int tick,boolean stopped){
        long now=System.nanoTime();
        Minecraft.getInstance().execute(()->{
            if(!multiplayer())return;
            snapshots++;
            if(stopped||sableStart==0||tick!=sableTick+1||millis<0){
                sableCount=0;sableMillis=0;sableStart=stopped?0:now;
            }else{
                sableMillis+=millis;
                if(++sableCount==5){
                    if(sableMillis>0){
                        record(sableStart,now,5,sableMillis*1_000_000L,"Sable snapshots");
                        sableTime=now;
                    }
                    sableStart=now;sableCount=0;sableMillis=0;
                }
            }
            sableTick=tick;
        });
    }
    static void tick(){
        var mc=Minecraft.getInstance();
        var connection=mc.getConnection();
        if(mc.level==null||mc.player==null||connection==null)return;
        if(mc.getSingleplayerServer()!=null&&mc.isPaused()){localTime=0;return;}
        long now=System.nanoTime();
        String dim=mc.level.dimension().location().toString();
        if(!dim.equals(dimension)){
            if(dimension!=null){
                event("Entered "+dim,WORLD);
                resetTiming();
            }
            dimension=dim;
        }
        boolean dying=mc.player.isDeadOrDying();
        if(dying!=dead)event(dying?"You died":"Respawned",WORLD);
        dead=dying;
        if(now<rosterCheck)return;
        rosterCheck=now+SECOND/4;
        long cutoff=now-600*SECOND;
        while(!samples.isEmpty()&&samples.getFirst().end<cutoff)samples.removeFirst();
        while(!events.isEmpty()&&events.getFirst().time<cutoff)events.removeFirst();
        var players=connection.getListedOnlinePlayers();
        if(!initialized&&players.isEmpty())return;
        var seen=new HashSet<UUID>();
        for(var player:players){
            var profile=player.getProfile();
            UUID id=profile.getId();
            if(mc.player.getUUID().equals(id))continue;
            seen.add(id);
            if(roster.put(id,profile.getName())==null&&initialized)event(profile.getName()+" joined",JOIN);
        }
        roster.entrySet().removeIf(entry->{
            if(seen.contains(entry.getKey()))return false;
            event(entry.getValue()+" left",LEAVE);
            return true;
        });
        initialized=true;
    }
}
