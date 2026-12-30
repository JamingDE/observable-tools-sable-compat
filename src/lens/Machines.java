package lens;

import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.core.BlockPos;

/** Work in plot space so that two ships passing each other never become one machine. */
final class Machines {
    static final Pattern LINK=Pattern.compile("(^|[:_])(shaft|belt|gearbox|cogwheel|pipe|cable|wire|chain|conveyor|clutch|encased_shaft|transmission|chute|funnel|tunnel|connector|girder|duct|axle)(_|$)");
    static class Node {
        final BlockPos p;
        final boolean link;
        final List<Report.Item> items=new ArrayList<>();
        final List<Node> near=new ArrayList<>();
        Group group;
        Node(Report.Item e){p=e.pos();link=Settings.values[3]!=2&&LINK.matcher(e.type()).find();}
    }
    static class Group {
        final List<Report.Item> items=new ArrayList<>();
        final BlockPos anchor;
        Group(Node seed){anchor=seed.p;add(seed);}
        void add(Node n){n.group=this;items.addAll(n.items);}
    }
    static List<List<Report.Item>> find(List<Report.Item> input){
        int[] rules=Settings.values;
        int reach=rules[0],density=rules[1],radius=rules[2],transport=rules[4];
        Map<BlockPos,Node> grid=new LinkedHashMap<>();
        for(var e:input)if(e.block())grid.computeIfAbsent(e.pos(),p->new Node(e)).items.add(e);
        var nodes=new ArrayList<>(grid.values());
        for(var n:nodes){
            for(int x=-reach;x<=reach;x++)for(int y=-reach;y<=reach;y++)for(int z=-reach;z<=reach;z++){
                int d=x*x+y*y+z*z;
                if(d==0||d>reach*reach)continue;
                Node other=grid.get(n.p.offset(x,y,z));
                if(other!=null&&!other.link)n.near.add(other);
            }
        }
        // Seed dense cores first. Sparse neighbours can join, but cannot propagate a bridge.
        nodes.sort(Comparator.comparingInt((Node n)->n.near.size()).reversed());
        List<List<Report.Item>> groups=new ArrayList<>();
        for(var seed:nodes){
            if(seed.link||seed.group!=null)continue;
            var g=new Group(seed);
            groups.add(g.items);
            var queue=new ArrayDeque<Node>();
            queue.add(seed);
            while(!queue.isEmpty()){
                var n=queue.remove();
                for(var b:n.near){
                    if(b.group!=null||b.p.distSqr(seed.p)>radius*radius)continue;
                    if(n.p.distSqr(b.p)>2 && (n.near.size()<density||b.near.size()<density-1))continue;
                    g.add(b);
                    if(b.near.size()>=density)queue.add(b);
                }
            }
        }
        // A connector gets one owner, never a union. Bound standalone transport runs too.
        for(var n:nodes)if(n.link&&rules[3]==0){
            Node best=null;
            double score=Double.MAX_VALUE;
            for(var b:n.near){
                double distance=n.p.distSqr(b.p)+0.02*n.p.distSqr(b.group.anchor);
                if(distance<score){score=distance;best=b;}
            }
            if(best!=null)best.group.add(n);
        }
        for(var seed:nodes)if(seed.group==null){
            var g=new Group(seed);groups.add(g.items);
            var queue=new ArrayDeque<Node>();queue.add(seed);
            while(!queue.isEmpty()){
                var n=queue.remove();
                for(var dir:net.minecraft.core.Direction.values()){
                    var b=grid.get(n.p.relative(dir));
                    if(b==null||b.group!=null||b.p.distSqr(seed.p)>transport*transport)continue;
                    g.add(b);queue.add(b);
                }
            }
        }
        for(var g:groups)g.sort(Comparator.comparingDouble(Report.Item::us).reversed());
        return groups;
    }
}
