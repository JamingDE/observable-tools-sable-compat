package lens;

import java.util.*;
import net.minecraft.world.level.ChunkPos;

final class Comparison {
    static final String[] TABS={"Types","Chunks","Positions","Claims"};
    final Report before,after;
    final Map<String,double[]> costs=new HashMap<>();
    double previous,current;
    Comparison(Report before,Report after){this.before=before;this.after=after;}
    void collect(Report r,int index,int mode,boolean local,int kind){
        for(var item:r.items){
            var loc=r.location(item);
            if(local&&(loc==null||!loc.nearby()))continue;
            if(kind==1&&!item.block()||kind==2&&item.block())continue;
            var p=loc==null?item.pos():loc.point().pos();
            String key=item.type();
            if(mode==2)key+="  /  "+item.dim()+"  /  "+(p==null?"unresolved":p.toShortString());
            if(mode==1||mode==3){
                var chunk=p==null?null:new ChunkPos(p);
                key=item.dim()+"  /  "+(chunk==null?"Unresolved":mode==1?chunk.x+", "+chunk.z:
                    r.claims.getOrDefault(chunk.toLong(),Bases.UNKNOWN).label());
            }
            double[] v=costs.computeIfAbsent(key,k->new double[4]);
            v[index]+=item.us();v[2+index]++;
            if(index==0)previous+=item.us();else current+=item.us();
        }
    }
    void compute(int mode,boolean local,int kind){
        previous=current=0;costs.clear();
        collect(before,0,mode,local,kind);collect(after,1,mode,local,kind);
    }
    static String delta(double diff){return (diff>0?"+":diff<0?"−":"")+Viewer.time(Math.abs(diff));}
}
