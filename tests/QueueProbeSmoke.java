package io.github.whitemoon319.yinli;

import java.io.File;
import java.util.*;
import static io.github.whitemoon319.yinli.ServiceProbe.*;
import static io.github.whitemoon319.yinli.ServiceProbe.Op.*;

/** No actual QQ process or service is involved. Writes go only to this in-memory queue. */
final class QueueProbeSmoke {
    private static final Entry A=new Entry(21,21,false), B=new Entry(22,22,false), C=new Entry(23,23,false);
    private static final Entry TEST=new Entry(ID,ID,true);
    private static void check(boolean ok,String msg) { if (!ok) throw new AssertionError(msg); }
    private static final class Fixture implements Port {
        final ArrayList<Entry> rows=new ArrayList<>(List.of(A,B,C));
        boolean paused=true,change,interrupted;
        int focus=1,mode=102,add,del;
        public String stage(){return "fixture";}
        public ServiceProbe.Queue snapshot(){ return new ServiceProbe.Queue(List.copyOf(rows),focus,mode,0); }
        public boolean paused(){return paused;}
        public void prepare(){if (change)Collections.swap(rows,0,2);}
        public int insert(){add++;rows.add(focus+1,TEST);if(interrupted)throw new IllegalStateException("late IPC error");return 0;}
        public void remove(){del++;int index=rows.indexOf(TEST);rows.remove(index);if(index<focus)focus--;}
        Result request(Op op,String stamp){return INSTANCE.run(this,op,stamp,()->true);}
        Result read(){return request(CHECK,"");}
    }
    static void run(File dir) throws Exception {
        var f=new Fixture();var original=f.snapshot();var checkOnly=f.read();
        check(checkOnly.getNext()==INSERT && f.add==0 && f.del==0,"read mutated queue");
        check(f.request(INSERT,checkOnly.getStamp()).getInserted() && f.rows.equals(List.of(A,B,TEST,C)),"insert");
        check(f.read().getNext()==REMOVE,"allow deletion");
        f.request(INSERT,checkOnly.getStamp());check(f.add==1,"repeat");
        var before=f.read();f.focus=2;f.request(REMOVE,before.getStamp());check(f.del==0,"removed playing song");
        f.focus=1;f.paused=false;check(f.read().getNext()==CHECK,"playing");
        f.paused=true;var removal=f.read();f.request(REMOVE,removal.getStamp());
        check(f.snapshot().equals(original) && f.del==1,"restore");
        System.out.println("PASS read only, insert once, exact restore, playing and focused item protected");
        f=new Fixture();f.mode=104;check(f.read().getNext()==CHECK,"shuffle");f.mode=103;
        f.change=true;var next=f.read();f.request(INSERT,next.getStamp());check(f.add==0,"reordered during prepare");
        f.change=false;next=f.read();INSTANCE.run(f,INSERT,next.getStamp(),()->false);check(f.add==0,"detached");
        f.rows.add(0,TEST);f.focus=2;next=f.read();f.request(REMOVE,next.getStamp());
        check(f.focus==1 && f.del==1 && f.rows.get(1)==B,"earlier entry moved focus");
        for(var q:List.of(new ServiceProbe.Queue(List.of(A,TEST,TEST),0,102,0),
                new ServiceProbe.Queue(List.of(A,new Entry(ID,ID,false)),0,102,0),
                new ServiceProbe.Queue(List.of(A,new Entry(12,ID,true)),0,102,0))) {
            try { q.validate();throw new AssertionError("accepted ambiguous queue"); }catch(IllegalArgumentException expected){}
        }
        check(!original.matchesChange(new ServiceProbe.Queue(List.of(A,B,TEST),1,102,0),INSERT),"missed missing song");
        check(!original.matchesChange(new ServiceProbe.Queue(List.of(A,B,TEST,C),0,102,0),INSERT),"missed focus change");
        System.out.println("PASS shuffle, stale panel, reordering, collision, duplicate, focus and missing entry rejection");
        f=new Fixture();f.interrupted=true;next=f.read();
        GlassLog.expectProbeWarning=true;
        try { f.request(INSERT,next.getStamp()); } finally { GlassLog.expectProbeWarning=false; }
        check(f.add==1 && f.read().getNext()==REMOVE,"ambiguous IPC retried");
        File clip=new File(dir,FILE);INSTANCE.writeClip(clip);INSTANCE.writeClip(clip);
        check(clip.length()==481488L,"silent clip size");
        try (var file=new java.io.RandomAccessFile(clip,"rw")){file.writeByte(0);}
        try { INSTANCE.writeClip(clip);throw new AssertionError("reused different file"); }catch(IllegalArgumentException expected){}
        check(clip.delete(),"fixture cleanup");
        var parent=java.nio.file.Files.createTempDirectory(dir.toPath(),"probe-root-");
        var actual=java.nio.file.Files.createDirectory(parent.resolve("data"));
        var alias=java.nio.file.Files.createSymbolicLink(parent.resolve("user0"),actual);
        var view=alias.resolve(FILE);var canonical=actual.resolve(FILE);
        check(!view.toFile().getAbsoluteFile().equals(view.toFile().getCanonicalFile()),"no alias in regression setup");
        INSTANCE.writeClip(view.toFile());INSTANCE.writeClip(canonical.toFile());INSTANCE.writeClip(view.toFile());
        check(java.nio.file.Files.isSameFile(view,canonical) && view.toFile().length()==481488,"alias did not reach same clip");
        System.out.println("PASS app cache directory alias, new file, canonical and alias reuse");
        var other=actual.resolve("untouched.mp3");java.nio.file.Files.move(canonical,other);
        for(var destination:List.of(other,actual.resolve("absent"))) {
            java.nio.file.Files.createSymbolicLink(canonical,destination);
            try { INSTANCE.writeClip(view.toFile());throw new AssertionError("followed file symlink"); }
            catch(IllegalArgumentException expected){check("clip-link".equals(expected.getMessage()),"wrong symlink rejection");}
            check(java.nio.file.Files.isSymbolicLink(canonical),"replaced symlink");
            java.nio.file.Files.delete(canonical);
        }
        check(java.nio.file.Files.size(other)==481488 && !actual.resolve("absent").toFile().exists(),"link target changed");
        java.nio.file.Files.delete(other);java.nio.file.Files.delete(alias);java.nio.file.Files.delete(actual);java.nio.file.Files.delete(parent);
        System.out.println("PASS existing and dangling clip links rejected without overwriting targets");
        System.out.println("PASS late submission error not repeated, verified silent clip, foreign bytes left alone");
    }
}
