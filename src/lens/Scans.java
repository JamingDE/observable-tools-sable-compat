package lens;

import dev.architectury.networking.NetworkManager;
import net.minecraft.client.Minecraft;
import observable.Observable;
import observable.client.Overlay;
import observable.client.ProfileScreen.Action;
import observable.net.BetterChannel;
import observable.net.C2SPacket;
import observable.shadow.kotlinx.serialization.protobuf.ProtoBuf;

public final class Scans {
    static int sampleSeconds;
    public static boolean muteResults(){return live||liveRequest;}
    static boolean live,pending,liveRequest;
    static long deadline,next,started,finish;
    static Action.TPSProfilerRunning observed;
    static boolean inProgress(){return pending||finish!=0;}
    static double progress(){
        return Math.clamp((double)(System.nanoTime()-started)/Math.max(1L,finish-started),0,1);
    }
    static void begin(long duration){
        started=System.nanoTime();
        finish=started+duration;
        deadline=finish+15_000_000_000L;
        if(!liveRequest)Tps.event("Scan started",Tps.SCAN);
    }
    static void observe(){
        if(action() instanceof Action.TPSProfilerRunning run&&run!=observed){
            observed=run;
            long left=run.getEndTime()-System.currentTimeMillis();
            if(!inProgress())begin(Math.clamp(left,1,600_000)*1_000_000L);
            else{
                long end=System.nanoTime()+left*1_000_000L;
                if(Math.abs(end-finish)<2_000_000_000L&&end>started){
                    finish=end;deadline=end+15_000_000_000L;
                }
            }
        }
        if(!pending&&finish!=0&&(System.nanoTime()>deadline||action() instanceof Action.NewProfile))finish=0;
    }
    static String message="";
    static Action action(){return Observable.INSTANCE.getPROFILE_SCREEN().getAction();}
    static boolean ready(){
        return Minecraft.getInstance().level!=null&&!inProgress()&&action() instanceof Action.NewProfile;
    }
    static void send(Object packet,byte[] bytes){
        var id=Observable.INSTANCE.getCHANNEL().getC2sLocation();
        if(!NetworkManager.canServerReceive(id))throw new IllegalStateException("Observable unavailable");
        NetworkManager.sendToServer(new BetterChannel.SerializedPayload(packet.getClass().getName(),bytes,id));
    }
    static void check(){
        if(Minecraft.getInstance().level==null||inProgress()||live||action() instanceof Action.TPSProfilerRunning)return;
        try{
            var p=C2SPacket.RequestAvailability.INSTANCE;
            send(p,ProtoBuf.Default.encodeToByteArray(p.serializer(),p));
        }catch(Exception e){message="Server has no Observable channel";}
    }
    static void start(boolean repeat){
        if(!ready()||repeat&&(!Settings.experimental()||!Overlay.INSTANCE.getEnabled()))return;
        try{
            int seconds=repeat?Settings.seconds():((Action.NewProfile)action()).getDuration();
            var p=new C2SPacket.InitTPSProfile(seconds,!repeat&&Observable.INSTANCE.getPROFILE_SCREEN().getSample());
            send(p,ProtoBuf.Default.encodeToByteArray(C2SPacket.InitTPSProfile.Companion.serializer(),p));
            if(repeat)sampleSeconds=seconds;
            live=liveRequest=repeat;
            pending=true;
            begin(seconds*1_000_000_000L);
            next=finish;
            message=repeat?"Live • sampling "+seconds+" s":"Scanning for "+seconds+" seconds…";
        }catch(Exception e){History.log(e);stop("Observable scan unavailable");}
    }
    static void stop(String reason){live=false;message=reason;}
    static void disconnect(){live=pending=liveRequest=false;message="";next=finish=0;observed=null;}
    static boolean received(){
        boolean transientRun=pending&&liveRequest;
        if(!transientRun)Tps.event("Report ready",Tps.SCAN);
        finish=0;
        if(pending)message=live?"Live • latest "+sampleSeconds+" s sample":transientRun?(Settings.experimental()?"Live stopped":""):"Scan complete";
        pending=liveRequest=false;
        return transientRun;
    }
    static void tick(){
        if(Minecraft.getInstance().level==null)return;
        observe();
        if(live&&(!Settings.experimental()||!Overlay.INSTANCE.getEnabled()))stop("Live stopped • overlay disabled");
        if(pending&&(System.nanoTime()>deadline||action()==Action.Companion.getNO_PERMISSIONS())){
            finish=0;pending=liveRequest=false;stop("Scan stopped • no result or permission");
        }
        if(live&&!pending&&System.nanoTime()>=next){
            if(ready())start(true);else stop("Live stopped • profiler busy");
        }
    }
}
